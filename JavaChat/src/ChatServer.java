import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class ChatServer {
    private static final String DEFAULT_HOST = "127.0.0.1";
    private static final int PORT = 5050;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final Pattern NICKNAME = Pattern.compile("[\\p{L}\\p{N}_-]{1,24}");

    private final Map<String, Session> online = new TreeMap<>();
    private final ChatGames games = new ChatGames();
    private final String adminCode = HexFormat.of().toHexDigits(new SecureRandom().nextLong());

    private enum Preference {
        COLOR, TIME, NOTICES, DM;

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    void main(String[] args) {
        if (args.length > 1) {
            System.err.println("Запуск: java ChatServer [локальный IP сервера]");
            return;
        }

        String host = args.length == 0 ? DEFAULT_HOST : args[0];
        try (ServerSocket listener = new ServerSocket(PORT, 50, InetAddress.getByName(host))) {
            ChatServer server = new ChatServer();
            System.out.println("Сервер " + host + ":" + PORT + " принимает подключения.");
            System.out.println("Вход администратора в чате: /admin " + server.adminCode);
            server.acceptClients(listener);
        } catch (IOException e) {
            System.err.println("Ошибка сервера на " + host + ":" + PORT + ": " + e.getMessage());
        }
    }

    private void acceptClients(ServerSocket listener) throws IOException {
        while (true) {
            Socket socket = listener.accept();
            Thread reader = new Thread(() -> handle(socket), "reader-" + socket.getPort());
            reader.setDaemon(true);
            reader.start();
        }
    }

    private void handle(Socket socket) {
        Session client = new Session(socket);
        Thread writer = new Thread(client::writeFrames, "writer-" + socket.getPort());
        writer.start();

        try (socket) {
            BufferedReader input = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            client.enqueue(frame("SYSTEM", "", "Введите никнейм. Для выхода введите /quit."));

            String line;
            while ((line = input.readLine()) != null) {
                String text = line.strip();
                if (text.equalsIgnoreCase("/quit")) {
                    break;
                }
                if (client.nickname == null) {
                    register(client, text);
                } else if (!text.isEmpty()) {
                    dispatch(client, text);
                }
            }
        } catch (IOException e) {
            if (!client.disconnectedByWriter) {
                System.err.println("Ошибка чтения от " + socket.getRemoteSocketAddress()
                        + ": " + e.getMessage());
            }
        } finally {
            writer.interrupt();
            unregister(client);
        }
    }

    private synchronized void register(Session client, String nickname) {
        if (!NICKNAME.matcher(nickname).matches()) {
            client.enqueue(frame("ERROR", "",
                    "Ник должен содержать от 1 до 24 букв, цифр, дефисов или подчёркиваний. Введите другой ник."));
            return;
        }

        String key = nicknameKey(nickname);
        if (online.containsKey(key)) {
            client.enqueue(frame("ERROR", "", "Этот ник уже занят. Введите другой ник."));
            return;
        }

        client.nickname = nickname;
        online.put(key, client);
        presence("Пользователь " + client.displayName() + " подключился.");
        client.enqueue(frame("INFO", "", "/help — команды, /settings — настройки, /games — игры."));
    }

    private synchronized void unregister(Session client) {
        if (removeParticipant(client)) {
            presence("Пользователь " + client.displayName() + " отключился.");
        }
    }

    private boolean removeParticipant(Session client) {
        if (client.nickname == null || !online.remove(nicknameKey(client.nickname), client)) {
            return false;
        }
        games.stop(client, true);
        return true;
    }

    private synchronized void dispatch(Session sender, String text) {
        if (sender.kicked) {
            return;
        }
        if (!text.startsWith("/")) {
            broadcast(frame("PUBLIC", sender.displayName(), text));
            return;
        }

        String[] parts = text.split("\\s+", 3);
        String argument = text.substring(parts[0].length()).strip();
        switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "/list" -> {
                String names = online.values().stream()
                        .map(Session::displayName)
                        .collect(Collectors.joining(", "));
                sender.enqueue(frame("INFO", "", "Онлайн (" + online.size() + "): " + names));
            }
            case "/w" -> whisper(sender, parts);
            case "/nick" -> rename(sender, argument);
            case "/color" -> changeNickColor(sender, argument);
            case "/admin" -> signInAdmin(sender, argument);
            case "/kick" -> kick(sender, argument);
            case "/settings" -> showSettings(sender);
            case "/set" -> changeSetting(sender, parts);
            case "/games" -> showGames(sender);
            case "/ttt" -> invite(sender, argument, ChatGames.Kind.TTT);
            case "/rps" -> invite(sender, argument, ChatGames.Kind.RPS);
            case "/accept" -> games.answer(sender, true);
            case "/decline" -> games.answer(sender, false);
            case "/move" -> games.move(sender, argument);
            case "/stopgame" -> games.stop(sender, false);
            case "/coin" -> flipCoin(sender, argument);
            case "/guess" -> games.solo(sender, ChatGames.Kind.NUMBER, argument);
            case "/word" -> games.solo(sender, ChatGames.Kind.WORD, argument);
            case "/roll" -> roll(sender, parts);
            case "/me" -> {
                if (argument.isEmpty()) {
                    sender.enqueue(frame("ERROR", "", "Использование: /me <действие>"));
                } else {
                    broadcast(frame("ACTION", sender.displayName(), argument));
                }
            }
            case "/help" -> {
                sender.enqueue(frame("INFO", "", "/list — показать участников онлайн."));
                sender.enqueue(frame("INFO", "", "/w <никнейм> <сообщение> — отправить личное сообщение."));
                sender.enqueue(frame("INFO", "", "/roll [грани] — бросить кубик. По умолчанию d20."));
                sender.enqueue(frame("INFO", "", "/me <действие> — отправить действие от своего имени."));
                sender.enqueue(frame("INFO", "", "/nick <новый_ник> — сменить ник."));
                sender.enqueue(frame("INFO", "", "/color <цвет> — цвет ника. /color — доступные цвета."));
                sender.enqueue(frame("INFO", "", "/admin <код> — войти как администратор. /kick <ник> — исключить участника."));
                sender.enqueue(frame("INFO", "", "/settings — показать настройки. /set <параметр> on|off — изменить."));
                sender.enqueue(frame("INFO", "", "/games — показать игры и игровые команды."));
                sender.enqueue(frame("INFO", "", "/help — показать команды."));
                sender.enqueue(frame("INFO", "", "/quit — выйти из чата."));
            }
            default -> sender.enqueue(frame("ERROR", "", "Неизвестная команда. Введите /help."));
        }
    }

    private void rename(Session client, String nickname) {
        if (!NICKNAME.matcher(nickname).matches()) {
            client.enqueue(frame("ERROR", "", "Использование: /nick <новый_ник>. От 1 до 24 букв, цифр, дефисов или подчёркиваний."));
            return;
        }
        String newKey = nicknameKey(nickname);
        Session occupant = online.get(newKey);
        if (occupant != null && occupant != client) {
            client.enqueue(frame("ERROR", "", "Этот ник уже занят."));
            return;
        }
        if (nickname.equals(client.nickname)) {
            client.enqueue(frame("INFO", "", "Ваш ник уже " + nickname + "."));
            return;
        }

        String oldName = client.displayName();
        online.remove(nicknameKey(client.nickname));
        client.nickname = nickname;
        online.put(newKey, client);
        broadcast(frame("SYSTEM", "", oldName + " меняет ник на " + client.displayName() + "."));
    }

    private static void changeNickColor(Session client, String argument) {
        if (argument.isEmpty()) {
            client.enqueue(frame("INFO", "", "Цвет ника: " + client.nickColor.key()
                    + ". Доступны " + NickColor.choices() + ". Пример: /color red."));
            return;
        }
        NickColor color = NickColor.parse(argument);
        if (color == null) {
            client.enqueue(frame("ERROR", "", "Неизвестный цвет. Доступны " + NickColor.choices() + "."));
            return;
        }
        client.nickColor = color;
        client.enqueue(frame("INFO", "", "Цвет ника " + client.displayName() + " изменён на " + color.key() + "."));
    }

    private void signInAdmin(Session client, String code) {
        if (code.isEmpty()) {
            client.enqueue(frame("INFO", "", "Использование: /admin <код>. Код указан в терминале сервера."));
            return;
        }
        if (!MessageDigest.isEqual(adminCode.getBytes(StandardCharsets.UTF_8), code.getBytes(StandardCharsets.UTF_8))) {
            client.enqueue(frame("ERROR", "", "Неверный код администратора."));
            return;
        }
        client.admin = true;
        client.enqueue(frame("INFO", "", "Права администратора получены. Используйте /kick <ник>."));
    }

    private void kick(Session admin, String nickname) {
        if (!admin.admin) {
            admin.enqueue(frame("ERROR", "", "Команда /kick доступна только администратору."));
            return;
        }
        if (nickname.isEmpty()) {
            admin.enqueue(frame("ERROR", "", "Использование: /kick <ник>."));
            return;
        }
        Session target = online.get(nicknameKey(nickname));
        if (target == null || target.socket.isClosed()) {
            admin.enqueue(frame("ERROR", "", "Участник с таким ником сейчас не в сети."));
            return;
        }
        if (target == admin) {
            admin.enqueue(frame("ERROR", "", "Чтобы самому выйти из чата, используйте /quit."));
            return;
        }

        target.kicked = true;
        removeParticipant(target);
        target.finishAfterNotice(frame("SYSTEM", "", "Администратор " + admin.displayName() + " исключил вас из чата."));
        broadcast(frame("SYSTEM", "", "Администратор " + admin.displayName()
                + " исключил участника " + target.displayName() + "."));
    }

    private static void showSettings(Session client) {
        client.enqueue(frame("INFO", "", "Ник: " + client.displayName() + " (/nick <новый_ник>). "
                + "Цвет ника: " + client.nickColor.key() + " (/color)."));
        client.enqueue(frame("INFO", "", "color — цвета, time — время, notices — вход и выход, dm — входящие ЛС."));
        StringBuilder values = new StringBuilder("Настройки:");
        for (Preference preference : Preference.values()) {
            values.append(" ").append(preference.key()).append("=")
                    .append(client.preferences.contains(preference) ? "on" : "off");
        }
        client.enqueue(frame("INFO", "", values.toString()));
        client.enqueue(frame("INFO", "", "Пример: /set color off. Настройки действуют до выхода из чата."));
    }

    private static void changeSetting(Session client, String[] parts) {
        if (parts.length != 3 || (!parts[2].equalsIgnoreCase("on") && !parts[2].equalsIgnoreCase("off"))) {
            client.enqueue(frame("ERROR", "", "Использование: /set <color|time|notices|dm> <on|off>"));
            return;
        }
        Preference preference;
        try {
            preference = Preference.valueOf(parts[1].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            client.enqueue(frame("ERROR", "", "Такой настройки нет. Список — /settings."));
            return;
        }

        boolean enabled = parts[2].equalsIgnoreCase("on");
        if (enabled) {
            client.preferences.add(preference);
        } else {
            client.preferences.remove(preference);
        }
        String value = enabled ? "on" : "off";
        if (preference == Preference.COLOR || preference == Preference.TIME) {
            client.enqueue(frame("SETTING", preference.key(), value));
        }
        client.enqueue(frame("INFO", "", "Настройка: " + preference.key() + " = " + value + "."));
    }

    private static void showGames(Session client) {
        client.gameMessage("/ttt <ник> — крестики-нолики. Ход: /move 1–9.");
        client.gameMessage("/rps <ник> — камень, ножницы, бумага. Например: /move камень.");
        client.gameMessage("/coin [орёл|решка] — подбросить монетку и при желании угадать сторону.");
        client.gameMessage("/guess — угадать число от 1 до 50. Ответ: /guess 25.");
        client.gameMessage("/word — угадать слово по перемешанным буквам. Ответ: /word <слово>.");
        client.gameMessage("/accept и /decline — ответить на приглашение. /stopgame — остановить игру или отменить приглашение.");
    }

    private void invite(Session sender, String target, ChatGames.Kind kind) {
        if (target.isEmpty()) {
            String command = kind == ChatGames.Kind.TTT ? "/ttt" : "/rps";
            sender.gameError("Использование: " + command + " <ник>.");
            return;
        }
        Session recipient = online.get(nicknameKey(target));
        if (recipient == null || recipient.socket.isClosed()) {
            sender.gameError("Участник с таким ником сейчас не в сети.");
            return;
        }
        games.invite(sender, recipient, kind);
    }

    private void flipCoin(Session sender, String argument) {
        String prediction = argument.toLowerCase(Locale.ROOT).replace('ё', 'е');
        if (!prediction.isEmpty() && !prediction.equals("орел") && !prediction.equals("решка")) {
            sender.gameError("Использование: /coin [орёл|решка]");
            return;
        }
        boolean heads = ThreadLocalRandom.current().nextBoolean();
        String message = "подбрасывает монетку → " + (heads ? "орёл" : "решка") + ".";
        if (!prediction.isEmpty()) {
            boolean correct = heads == prediction.equals("орел");
            message += correct ? " Прогноз верный!" : " Прогноз не сбылся.";
        }
        broadcast(frame("ACTION", sender.displayName(), message));
    }

    private void roll(Session sender, String[] parts) {
        int sides = 20;
        if (parts.length > 1) {
            try {
                sides = parts.length == 2 ? Integer.parseInt(parts[1]) : 0;
            } catch (NumberFormatException e) {
                sides = 0;
            }
        }
        if (sides < 2 || sides > 1000) {
            sender.enqueue(frame("ERROR", "", "Использование: /roll [число граней от 2 до 1000]"));
            return;
        }

        int result = ThreadLocalRandom.current().nextInt(1, sides + 1);
        broadcast(frame("ACTION", sender.displayName(), "бросает d" + sides + " → " + result));
    }

    private void whisper(Session sender, String[] parts) {
        if (parts.length < 3 || parts[2].isBlank()) {
            sender.enqueue(frame("ERROR", "", "Использование: /w <никнейм> <сообщение>"));
            return;
        }

        Session recipient = online.get(nicknameKey(parts[1]));
        if (recipient == null || recipient.socket.isClosed()) {
            sender.enqueue(frame("ERROR", "", "Пользователь с таким ником сейчас не в сети."));
            return;
        }
        if (!recipient.preferences.contains(Preference.DM)) {
            sender.enqueue(frame("ERROR", "", "У этого пользователя отключены входящие личные сообщения."));
            return;
        }

        if (!recipient.enqueue(frame("WHISPER", sender.displayName(), parts[2]))) {
            sender.enqueue(frame("ERROR", "", "Личное сообщение не доставлено."));
            return;
        }
        if (sender != recipient) {
            sender.enqueue(frame("WHISPER_SENT", recipient.displayName(), parts[2]));
        }
    }

    private void broadcast(String message) {
        for (Session client : online.values()) {
            client.enqueue(message);
        }
    }

    private void presence(String message) {
        String notification = frame("SYSTEM", "", message);
        for (Session client : online.values()) {
            if (client.preferences.contains(Preference.NOTICES)) {
                client.enqueue(notification);
            }
        }
    }

    private static String nicknameKey(String nickname) {
        return nickname.toLowerCase(Locale.ROOT);
    }

    private static String frame(String type, String nickname, String body) {
        return type + "\t" + LocalTime.now().format(CLOCK) + "\t" + nickname + "\t" + body;
    }

    private static final class Session implements ChatGames.Player {
        private final Socket socket;
        private final BlockingQueue<String> outbox = new ArrayBlockingQueue<>(256);
        private final EnumSet<Preference> preferences = EnumSet.allOf(Preference.class);
        private String nickname;
        private NickColor nickColor = NickColor.CYAN;
        private boolean admin;
        private boolean kicked;
        private volatile boolean disconnectedByWriter;

        private Session(Socket socket) {
            this.socket = socket;
        }

        @Override
        public String displayName() {
            return nickColor.marked(nickname);
        }

        @Override
        public void gameMessage(String text) {
            enqueue(frame("GAME", "", text));
        }

        @Override
        public void gameError(String text) {
            enqueue(frame("ERROR", "", text));
        }

        private boolean enqueue(String message) {
            if (socket.isClosed()) {
                return false;
            }
            if (outbox.offer(message)) {
                return true;
            }
            disconnect();
            return false;
        }

        private void writeFrames() {
            try {
                BufferedWriter output = new BufferedWriter(
                        new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
                while (true) {
                    String frame = outbox.take();
                    if (frame.isEmpty()) {
                        disconnect();
                        return;
                    }
                    output.write(frame);
                    output.newLine();
                    output.flush();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException e) {
                if (!socket.isClosed()) {
                    System.err.println("Ошибка отправки к " + socket.getRemoteSocketAddress()
                            + ": " + e.getMessage());
                    disconnect();
                }
            }
        }

        private void finishAfterNotice(String notice) {
            outbox.clear();
            outbox.add(notice);
            outbox.add("");
            CompletableFuture.delayedExecutor(1, TimeUnit.SECONDS).execute(this::disconnect);
        }

        private void disconnect() {
            disconnectedByWriter = true;
            try {
                socket.close();
            } catch (IOException e) {
                System.err.println("Ошибка при закрытии соединения: " + e.getMessage());
            }
        }
    }
}

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.regex.Matcher;

public class ChatClient {
    private static final String DEFAULT_HOST = "127.0.0.1";
    private static final int PORT = 5050;
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");
    private static final String RESET = "\u001B[0m";
    private static final String CYAN = "\u001B[36m";
    private static final String YELLOW = "\u001B[33m";
    private static final String GREEN = "\u001B[32m";
    private static final String MAGENTA = "\u001B[35m";
    private static final String RED = "\u001B[31m";
    private static volatile boolean useColor = true;
    private static volatile boolean showTime = true;
    private static final boolean CONSOLE_BRIDGE = Boolean.getBoolean("chat.console.bridge");
    private static final boolean AUTO_GUEST = Boolean.getBoolean("chat.console.guest");
    private static final PrintStream DISPLAY = CONSOLE_BRIDGE
            ? new PrintStream(System.out, true, StandardCharsets.UTF_8) : System.out;
    private static final PrintStream ERRORS = CONSOLE_BRIDGE
            ? new PrintStream(System.err, true, StandardCharsets.UTF_8) : System.err;

    void main(String[] args) {
        if (args.length > 1) {
            showLocalError("Запуск: java ChatClient [IP сервера]");
            return;
        }

        String host = args.length == 0 ? DEFAULT_HOST : args[0];
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, PORT), 5_000);
            BufferedReader incoming = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter outgoing = new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));

            if (AUTO_GUEST) {
                String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
                sendLine(outgoing, "Гость-" + suffix);
            }

            Thread network = new Thread(() -> receive(incoming), "network-reader");
            Thread keyboard = new Thread(() -> send(socket, outgoing), "keyboard-reader");

            keyboard.setDaemon(true);
            network.start();
            keyboard.start();
            network.join();
        } catch (IOException e) {
            showLocalError("Ошибка соединения с " + host + ":" + PORT + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void send(Socket socket, BufferedWriter outgoing) {

        Console console = System.console();
        Charset charset = CONSOLE_BRIDGE ? StandardCharsets.UTF_8
                : console == null ? Charset.defaultCharset() : console.charset();
        BufferedReader keyboard = new BufferedReader(new InputStreamReader(System.in, charset));

        try {
            String line;
            while ((line = keyboard.readLine()) != null) {
                sendLine(outgoing, line);
                if (line.strip().equalsIgnoreCase("/quit")) {
                    break;
                }
            }
            if (!socket.isClosed()) {
                socket.shutdownOutput();
            }
        } catch (IOException e) {
            if (!socket.isClosed()) {
                showLocalError("Ошибка ввода или отправки: " + e.getMessage());
                closeAfterError(socket);
            }
        }
    }

    private static void sendLine(BufferedWriter outgoing, String line) throws IOException {
        outgoing.write(line);
        outgoing.newLine();
        outgoing.flush();
    }

    private static void receive(BufferedReader incoming) {
        try {
            String line;
            while ((line = incoming.readLine()) != null) {
                render(line);
            }
            DISPLAY.println(timePrefix(LocalTime.now().format(CLOCK)) + styled(YELLOW, "Соединение закрыто."));
        } catch (IOException e) {
            showLocalError("Ошибка при чтении из сети: " + e.getMessage());
        }
    }

    private static void render(String line) {
        String[] fields = line.split("\t", 4);
        if (fields.length != 4 || !fields[1].matches("[0-9]{2}:[0-9]{2}")) {
            showLocalError("Некорректный ответ сервера.");
            return;
        }

        String body = plainText(fields[3]);
        if (AUTO_GUEST && fields[0].equals("SYSTEM")
                && body.equals("Введите никнейм. Для выхода введите /quit.")) {
            return;
        }
        if (fields[0].equals("SETTING")) {
            if (fields[2].equals("color")) {
                useColor = body.equals("on");
            } else if (fields[2].equals("time")) {
                showTime = body.equals("on");
            }
            return;
        }
        String name = markedText(fields[2], CYAN);
        String message = switch (fields[0]) {
            case "PUBLIC" -> name + ": " + body;
            case "ACTION" -> styled(GREEN, "* ") + name + styled(GREEN, " " + body);
            case "WHISPER" -> styled(CYAN, "[ЛС] ") + name + ": " + body;
            case "WHISPER_SENT" -> styled(CYAN, "[ЛС для ") + name + styled(CYAN, "]") + ": " + body;
            case "SYSTEM" -> markedText("[Система] " + fields[3], YELLOW);
            case "GAME" -> markedText("[Игра] " + fields[3], MAGENTA);
            case "INFO" -> markedText(fields[3], GREEN);
            case "ERROR" -> markedText("[Ошибка] " + fields[3], RED);
            default -> styled(RED, "[Ошибка] Неизвестный тип сообщения.");
        };
        DISPLAY.println(timePrefix(fields[1]) + message);
    }

    private static String markedText(String text, String defaultColor) {
        Matcher names = NickColor.MARKED_NAME.matcher(text);
        StringBuilder result = new StringBuilder();
        int start = 0;
        while (names.find()) {
            result.append(styled(defaultColor, plainText(text.substring(start, names.start()))));
            NickColor color = NickColor.fromMarker(names.group(1).charAt(0));
            result.append(styled(color.ansi(), names.group(2)));
            start = names.end();
        }
        return result.append(styled(defaultColor, plainText(text.substring(start)))).toString();
    }

    private static String plainText(String text) {
        return text.replace('\t', ' ').replaceAll("\\p{Cc}", "");
    }

    private static String timePrefix(String time) {
        return showTime ? "[" + time + "] " : "";
    }

    private static String styled(String color, String text) {
        return useColor && !text.isEmpty() ? color + text + RESET : text;
    }

    private static void showLocalError(String text) {
        ERRORS.println(timePrefix(LocalTime.now().format(CLOCK)) + styled(RED, "[Ошибка] " + plainText(text)));
    }

    private static void closeAfterError(Socket socket) {
        try {
            socket.close();
        } catch (IOException e) {
            showLocalError("Не удалось закрыть соединение: " + e.getMessage());
        }
    }
}

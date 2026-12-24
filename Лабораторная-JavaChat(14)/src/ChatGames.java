import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

final class ChatGames {
    interface Player {
        String displayName();
        void gameMessage(String text);
        void gameError(String text);
    }

    enum Kind {
        TTT("Крестики-нолики"), RPS("Камень, ножницы, бумага"),
        NUMBER("Угадай число"), WORD("Угадай слово");

        final String title;

        Kind(String title) {
            this.title = title;
        }
    }

    private record Invitation(Player from, Player to, Kind kind) {
        Player other(Player player) {
            return player == from ? to : from;
        }
    }

    private static final int[][] WINS = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6},
            {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}
    };
    private static final String[] WORDS = {
            "компас", "фонарь", "облако", "гитара", "ноутбук", "радуга", "планета", "рюкзак"
    };

    private final Map<Player, Invitation> invitations = new HashMap<>();
    private final Map<Player, Game> games = new HashMap<>();

    void invite(Player from, Player to, Kind kind) {
        if (from == to) {
            from.gameError("Выбери другого участника.");
        } else if (busy(from)) {
            from.gameError("Сначала завершите текущую игру или приглашение через /stopgame.");
        } else if (busy(to)) {
            from.gameError("Этот участник сейчас занят другой игрой.");
        } else {
            Invitation invitation = new Invitation(from, to, kind);
            invitations.put(from, invitation);
            invitations.put(to, invitation);
            from.gameMessage("Приглашение отправлено: " + kind.title + " → " + to.displayName() + ".");
            to.gameMessage(from.displayName() + " приглашает сыграть: " + kind.title + ". /accept или /decline");
        }
    }

    void answer(Player player, boolean accepted) {
        Invitation invitation = invitations.get(player);
        if (invitation == null || invitation.to() != player) {
            player.gameError("У вас нет входящего приглашения.");
            return;
        }

        clear(invitation);
        if (accepted) {
            Game game = switch (invitation.kind()) {
                case TTT -> new TicTacToe(invitation.from(), player);
                case RPS -> new RockPaperScissors(invitation.from(), player);
                default -> throw new IllegalStateException("Ожидалась парная игра");
            };
            start(game);
        } else {
            invitation.from().gameMessage(player.displayName() + " отклонил приглашение.");
            player.gameMessage("Приглашение отклонено.");
        }
    }

    void solo(Player player, Kind kind, String answer) {
        if (answer.isEmpty()) {
            if (busy(player)) {
                player.gameError("Сначала завершите текущую игру или приглашение через /stopgame.");
                return;
            }
            Game game = switch (kind) {
                case NUMBER -> new GuessNumber(player);
                case WORD -> new GuessWord(player);
                default -> throw new IllegalStateException("Ожидалась одиночная игра");
            };
            start(game);
            return;
        }

        Game game = games.get(player);
        if (game == null || game.kind != kind) {
            String command = kind == Kind.NUMBER ? "/guess" : "/word";
            player.gameError("Начните игру командой " + command + ".");
            return;
        }
        game.move(player, answer);
    }

    void move(Player player, String text) {
        Game game = games.get(player);
        if (game == null) {
            player.gameError("Сейчас у вас нет игры. Список игр — /games.");
            return;
        }
        game.move(player, text);
    }

    void stop(Player player, boolean disconnecting) {
        Invitation invitation = invitations.get(player);
        if (invitation != null) {
            clear(invitation);
            invitation.other(player).gameMessage("Приглашение отменено (" + player.displayName() + ").");
            if (!disconnecting) {
                player.gameMessage("Приглашение отменено.");
            }
            return;
        }

        Game game = games.get(player);
        if (game == null) {
            if (!disconnecting) {
                player.gameError("У вас нет активной игры или приглашения.");
            }
            return;
        }

        String reason = player.displayName() + (disconnecting ? " отключился. Игра завершена." : " завершил игру.");
        finish(game);
        if (!disconnecting) {
            player.gameMessage("Игра завершена.");
        }
        if (game.second != null) {
            game.other(player).gameMessage(reason);
        }
    }

    private boolean busy(Player player) {
        return games.containsKey(player) || invitations.containsKey(player);
    }

    private void clear(Invitation invitation) {
        invitations.remove(invitation.from());
        invitations.remove(invitation.to());
    }

    private void start(Game game) {
        games.put(game.first, game);
        if (game.second != null) {
            games.put(game.second, game);
        }
        game.begin();
    }

    private void finish(Game game) {
        games.remove(game.first);
        if (game.second != null) {
            games.remove(game.second);
        }
    }

    private abstract class Game {
        final Kind kind;
        final Player first;
        final Player second;

        Game(Kind kind, Player first, Player second) {
            this.kind = kind;
            this.first = first;
            this.second = second;
        }

        abstract void begin();
        abstract void move(Player player, String move);

        final void tell(String text) {
            first.gameMessage(text);
            if (second != null) {
                second.gameMessage(text);
            }
        }

        final Player other(Player player) {
            return player == first ? second : first;
        }

        final void end(String text) {
            tell(text);
            finish(this);
        }
    }

    private final class TicTacToe extends Game {
        private final char[] board = "123456789".toCharArray();
        private Player turn;
        private int moves;

        TicTacToe(Player first, Player second) {
            super(Kind.TTT, first, second);
            turn = first;
        }

        @Override
        void begin() {
            tell("Крестики-нолики: " + first.displayName() + " играет за X, " + second.displayName() + " за O.");
            displayBoard();
            tell("Ходит " + turn.displayName() + ". Выбери клетку командой /move 1–9.");
        }

        @Override
        void move(Player player, String text) {
            if (player != turn) {
                player.gameError("Сейчас ходит " + turn.displayName() + ".");
                return;
            }
            int position = number(text) - 1;
            if (position < 0 || position >= board.length) {
                player.gameError("Укажи номер клетки от 1 до 9: /move 5.");
                return;
            }
            if (board[position] == 'X' || board[position] == 'O') {
                player.gameError("Эта клетка уже занята.");
                return;
            }

            char symbol = player == first ? 'X' : 'O';
            board[position] = symbol;
            moves++;
            displayBoard();
            if (hasLine(symbol)) {
                end("Победитель: " + player.displayName() + " (" + symbol + ")!");
            } else if (moves == board.length) {
                end("Ничья! Все клетки заняты.");
            } else {
                turn = other(player);
                tell("Ходит " + turn.displayName() + ".");
            }
        }

        private boolean hasLine(char symbol) {
            return Arrays.stream(WINS).anyMatch(line ->
                    board[line[0]] == symbol && board[line[1]] == symbol && board[line[2]] == symbol);
        }

        private void displayBoard() {
            for (int i = 0; i < board.length; i += 3) {
                tell("  " + board[i] + " | " + board[i + 1] + " | " + board[i + 2]);
            }
        }
    }

    private enum Hand {
        ROCK("камень"), PAPER("бумага"), SCISSORS("ножницы");

        final String label;

        Hand(String label) {
            this.label = label;
        }

        static Hand parse(String input) {
            return switch (input.toLowerCase(Locale.ROOT)) {
                case "камень", "rock" -> ROCK;
                case "бумага", "paper" -> PAPER;
                case "ножницы", "scissors" -> SCISSORS;
                default -> null;
            };
        }

        boolean beats(Hand opponent) {
            return switch (this) {
                case ROCK -> opponent == SCISSORS;
                case PAPER -> opponent == ROCK;
                case SCISSORS -> opponent == PAPER;
            };
        }
    }

    private final class RockPaperScissors extends Game {
        private Hand firstHand;
        private Hand secondHand;

        RockPaperScissors(Player first, Player second) {
            super(Kind.RPS, first, second);
        }

        @Override
        void begin() {
            tell("Камень, ножницы, бумага. Сделай выбор: /move камень, /move ножницы или /move бумага.");
        }

        @Override
        void move(Player player, String move) {
            Hand hand = Hand.parse(move);
            if (hand == null) {
                player.gameError("Выбери камень, ножницы или бумагу, например /move камень.");
                return;
            }
            if (player == first ? firstHand != null : secondHand != null) {
                player.gameError("Выбор уже принят. Ждём второго игрока.");
                return;
            }

            if (player == first) {
                firstHand = hand;
            } else {
                secondHand = hand;
            }
            if (firstHand == null || secondHand == null) {
                player.gameMessage("Выбор принят. Соперник увидит его после своего хода.");
                return;
            }

            tell(first.displayName() + " — " + firstHand.label + ", " + second.displayName() + " — " + secondHand.label + ".");
            if (firstHand == secondHand) {
                end("Ничья!");
            } else {
                Player winner = firstHand.beats(secondHand) ? first : second;
                end("Победитель: " + winner.displayName() + "!");
            }
        }
    }

    private final class GuessNumber extends Game {
        private final int secret = ThreadLocalRandom.current().nextInt(1, 51);
        private int attempts = 7;

        GuessNumber(Player player) {
            super(Kind.NUMBER, player, null);
        }

        @Override
        void begin() {
            tell("Угадай число от 1 до 50 за 7 попыток. Например: /guess 25.");
        }

        @Override
        void move(Player player, String move) {
            int value = number(move);
            if (value < 1 || value > 50) {
                player.gameError("Введи число от 1 до 50, например /guess 25.");
            } else if (value == secret) {
                end("Угадано! Это число " + secret + ".");
            } else if (--attempts == 0) {
                end("Попытки закончились. Загаданное число: " + secret + ".");
            } else {
                tell((value < secret ? "Загаданное число больше." : "Загаданное число меньше.")
                        + " Попыток осталось: " + attempts + ".");
            }
        }
    }

    private final class GuessWord extends Game {
        private final String secret = WORDS[ThreadLocalRandom.current().nextInt(WORDS.length)];
        private int attempts = 5;

        GuessWord(Player player) {
            super(Kind.WORD, player, null);
        }

        @Override
        void begin() {
            tell("Угадай слово из этих букв: " + scramble(secret) + ". У тебя 5 попыток. Ответ: /word <слово>.");
        }

        @Override
        void move(Player player, String move) {
            if (move.isEmpty()) {
                player.gameError("Введи ответ командой /word <слово>.");
            } else if (secret.equalsIgnoreCase(move)) {
                end("Угадано! Слово — «" + secret + "».");
            } else if (--attempts == 0) {
                end("Попытки закончились. Загаданное слово — «" + secret + "».");
            } else {
                tell("Пока мимо. Попыток осталось: " + attempts + ".");
            }
        }
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String scramble(String word) {
        char[] chars = word.toCharArray();
        for (int i = chars.length - 1; i > 0; i--) {
            int j = ThreadLocalRandom.current().nextInt(i + 1);
            char saved = chars[i];
            chars[i] = chars[j];
            chars[j] = saved;
        }
        String shuffled = new String(chars);
        return shuffled.equals(word) ? word.substring(1) + word.charAt(0) : shuffled;
    }
}

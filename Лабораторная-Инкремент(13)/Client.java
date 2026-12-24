import java.io.*;
import java.net.Socket;
import java.util.Scanner;

public class Client {

    public static void main(String[] args) {

        try (
                Socket socket = new Socket("localhost", 8080);
                DataInputStream in = new DataInputStream(socket.getInputStream());
                DataOutputStream out = new DataOutputStream(socket.getOutputStream());
                Scanner scanner = new Scanner(System.in)
        ) {

            System.out.println("Соединение с сервером установлено.");

            while (true) {

                System.out.print("Введите число (0 — выход): ");
                String text = scanner.nextLine().trim();

                if (text.equalsIgnoreCase("exit")) {
                    break;
                }

                int number;

                try {
                    number = Integer.parseInt(text);
                } catch (NumberFormatException e) {
                    System.out.println("Ошибка: нужно ввести целое число.");
                    continue;
                }

                if (number == 0) {
                    break;
                }

                out.writeInt(number);

                long result = in.readLong();

                System.out.println("Ответ сервера: " + result);
            }

            System.out.println("Клиент отключён.");

        } catch (IOException e) {
            System.out.println("Ошибка: " + e.getMessage());
        }
    }
}

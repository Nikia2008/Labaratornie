import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;

public class Server {

    public static void main(String[] args) {

        try (ServerSocket server = new ServerSocket(8080)) {

            System.out.println("Сервер запущен. Ожидание клиента...");

            while (true) {

                try (
                        Socket client = server.accept();
                        DataInputStream in = new DataInputStream(client.getInputStream());
                        DataOutputStream out = new DataOutputStream(client.getOutputStream())
                ) {

                    System.out.println("Клиент подключился.");

                    while (true) {

                        int number = in.readInt();

                        System.out.println("Получено число: " + number);

                        long result = number + 1L;

                        out.writeLong(result);
                        out.flush();

                        System.out.println("Отправлен результат: " + result);
                    }

                } catch (EOFException e) {
                    System.out.println("Клиент отключился.");

                } catch (IOException e) {
                    System.out.println("Ошибка клиента: " + e.getMessage());
                }
            }

        } catch (IOException e) {
            System.out.println("Ошибка запуска сервера: " + e.getMessage());
        }
    }
}

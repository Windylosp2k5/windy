package GAME_UDP;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

public class GameClient {
    public static void main(String[] args) throws Exception {
        // Mặc định kết nối localhost; có thể truyền IP server qua tham số
        String host = args.length > 0 ? args[0] : "localhost";
        InetAddress server = InetAddress.getByName(host);
        DatagramSocket socket = new DatagramSocket();
        BufferedReader br = new BufferedReader(new InputStreamReader(System.in));

        System.out.println("=== TRO CHOI DOAN SO (UDP) ===");
        System.out.println("Lenh: LOGIN <ten> | CREATE <phong> | JOIN <phong> | LEAVE | START");
        System.out.println("      GUESS <so> | PLAYERS | ROOMS | RANK | HISTORY | QUIT");

        // Luồng nhận thông báo từ server
        Thread nhan = new Thread(() -> {
            try {
                while (true) {
                    byte[] data = new byte[2048];
                    DatagramPacket p = new DatagramPacket(data, data.length);
                    socket.receive(p);
                    System.out.println(new String(
                        data, 0, p.getLength(), StandardCharsets.UTF_8));
                }
            } catch (IOException e) {
                // socket đã đóng
            }
        });
        nhan.start();

        // Tin nhip tim: moi 5 giay bao cho server biet client con song
        Thread ping = new Thread(() -> {
            try {
                while (true) {
                    Thread.sleep(5000);
                    byte[] d = "PING".getBytes(StandardCharsets.UTF_8);
                    socket.send(new DatagramPacket(d, d.length, server, 9890));
                }
            } catch (Exception e) {
                // socket da dong
            }
        });
        ping.setDaemon(true);
        ping.start();

        String line;
        while ((line = br.readLine()) != null) {
            byte[] data = line.getBytes(StandardCharsets.UTF_8);
            socket.send(new DatagramPacket(data, data.length, server, 9890));
            if (line.trim().equalsIgnoreCase("QUIT")) {
                Thread.sleep(300); // chờ nhận lời chào tạm biệt
                break;
            }
        }
        socket.close();
    }
}
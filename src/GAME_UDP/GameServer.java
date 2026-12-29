package GAME_UDP;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class GameServer {
    static final int PORT = 9890;
    static final String FILE = "ketqua.txt";      // tong diem
    static final String HISTORY = "lichsu.txt";   // lich su tung van
    static final long TIMEOUT_MS = 15000;         // 15 giay khong co tin => mat ket noi

    static DatagramSocket socket;
    static Random rd = new Random();

    // dia chi client -> ten nguoi choi
    static Map<SocketAddress, String> players = new HashMap<>();
    // dia chi client -> ten phong dang o
    static Map<SocketAddress, String> inRoom = new HashMap<>();
    // ten phong -> phong
    static Map<String, Room> rooms = new LinkedHashMap<>();
    // ten nguoi choi -> tong diem
    static Map<String, Integer> scores = new HashMap<>();
    // lan cuoi server nhan duoc tin (hoac PING) cua tung nguoi choi
    static Map<SocketAddress, Long> lastSeen = new HashMap<>();
    // client giao dien dang theo doi danh sach phong / xep hang (lenh WATCH)
    static Set<SocketAddress> watchers = new HashSet<>();

    static class Room {
        String name;
        SocketAddress owner;
        List<SocketAddress> members = new ArrayList<>();
        int secret;
        boolean playing;
        int luot;
        int turn; // chi so trong members cua nguoi dang den luot
    }

    public static void main(String[] args) throws Exception {
        socket = new DatagramSocket(PORT);
        socket.setSoTimeout(1000); // de dinh ky kiem tra timeout
        load();
        System.out.println("Game server dang chay o cong " + PORT + "...");

        long lastSweep = 0;
        while (true) {
            byte[] data = new byte[2048];
            DatagramPacket packet = new DatagramPacket(data, data.length);
            try {
                socket.receive(packet);
                String msg = new String(data, 0, packet.getLength(), StandardCharsets.UTF_8);
                SocketAddress from = packet.getSocketAddress();
                if (players.containsKey(from)) lastSeen.put(from, System.currentTimeMillis());
                xuLy(from, msg);
            } catch (SocketTimeoutException e) {
                // het 1 giay khong co goi tin, chi de quay lai kiem tra timeout
            } catch (Exception e) {
                e.printStackTrace();
            }

            long now = System.currentTimeMillis();
            if (now - lastSweep >= 1000) {
                lastSweep = now;
                try {
                    kiemTraTimeout();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    // ---------- Phat hien nguoi choi mat ket noi ----------
    static void kiemTraTimeout() throws IOException {
        long now = System.currentTimeMillis();
        for (SocketAddress a : new ArrayList<>(players.keySet())) {
            Long t = lastSeen.get(a);
            if (t != null && now - t > TIMEOUT_MS) {
                System.out.println("Mat ket noi: " + players.get(a));
                dropPlayer(a);
            }
        }
    }

    static void dropPlayer(SocketAddress from) throws IOException {
        if (inRoom.containsKey(from)) leave(from);
        players.remove(from);
        lastSeen.remove(from);
        watchers.remove(from);
    }

    // ---------- Xu ly lenh ----------
    static void xuLy(SocketAddress from, String msg) throws IOException {
        String[] p = msg.trim().split("\\s+", 2);
        String cmd = p[0].toUpperCase();
        String arg = p.length > 1 ? p[1].trim() : "";

        if (cmd.equals("PING")) return; // tin nhip tim, khong can ghi log
        System.out.println("[" + from + "] " + msg);

        if (cmd.equals("LOGIN")) { login(from, arg); return; }
        if (!players.containsKey(from)) {
            gui(from, "Ban chua dang nhap. Dung: LOGIN <ten>");
            return;
        }
        switch (cmd) {
            case "CREATE":  create(from, arg); break;
            case "JOIN":    join(from, arg); break;
            case "LEAVE":   leave(from); break;
            case "START":   start(from); break;
            case "GUESS":   guess(from, arg); break;
            case "PLAYERS": listPlayers(from); break;
            case "ROOMS":   listRooms(from); break;
            case "RANK":    gui(from, rankText()); break;
            case "HISTORY": lichSu(from); break;
            case "WATCH":   watchers.add(from); listRooms(from); break;
            case "QUIT":    quit(from); break;
            default: gui(from, "Lenh khong hop le.");
        }
    }

    // 1. Dang nhap
    static void login(SocketAddress from, String name) throws IOException {
        if (name.isEmpty() || name.contains(" ")) {
            gui(from, "Ten khong hop le (khong de trong, khong co dau cach).");
        } else if (players.containsKey(from)) {
            gui(from, "Ban da dang nhap roi.");
        } else if (players.containsValue(name)) {
            gui(from, "Ten '" + name + "' dang co nguoi dung, hay chon ten khac.");
        } else {
            players.put(from, name);
            lastSeen.put(from, System.currentTimeMillis());
            scores.putIfAbsent(name, 0);
            gui(from, "Dang nhap thanh cong. Xin chao " + name
                + " (diem hien tai: " + scores.get(name) + ")");
        }
    }

    // 2. Tao phong
    static void create(SocketAddress from, String name) throws IOException {
        if (name.isEmpty()) { gui(from, "Dung: CREATE <ten phong>"); return; }
        if (inRoom.containsKey(from)) { gui(from, "Ban dang o trong phong, go LEAVE truoc."); return; }
        if (rooms.containsKey(name)) { gui(from, "Phong da ton tai."); return; }
        Room r = new Room();
        r.name = name;
        r.owner = from;
        r.members.add(from);
        rooms.put(name, r);
        inRoom.put(from, name);
        gui(from, "Da tao phong '" + name + "'. Ban la chu phong, doi nguoi khac vao roi go START.");
        capNhatDanhSach();
    }

    // 3. Tham gia phong
    static void join(SocketAddress from, String name) throws IOException {
        Room r = rooms.get(name);
        if (inRoom.containsKey(from)) { gui(from, "Ban dang o trong phong, go LEAVE truoc."); return; }
        if (r == null) { gui(from, "Khong co phong '" + name + "'."); return; }
        if (r.playing) { gui(from, "Phong dang choi, hay vao sau."); return; }
        r.members.add(from);
        inRoom.put(from, name);
        broadcast(r, "*** " + players.get(from) + " da vao phong (" + r.members.size() + " nguoi)");
        capNhatDanhSach();
    }

    // 4. Quan ly nguoi choi: roi phong
    static void leave(SocketAddress from) throws IOException {
        String rn = inRoom.get(from);
        if (rn == null) { gui(from, "Ban khong o phong nao."); return; }
        Room r = rooms.get(rn);
        int idx = r.members.indexOf(from);
        r.members.remove(from);
        inRoom.remove(from);
        gui(from, "Ban da roi phong '" + rn + "'.");
        if (r.members.isEmpty()) {
            rooms.remove(rn);
            capNhatDanhSach();
            return;
        }
        broadcast(r, "*** " + players.get(from) + " da roi phong");
        if (r.owner.equals(from)) {
            r.owner = r.members.get(0);
            broadcast(r, "*** " + players.get(r.owner) + " la chu phong moi");
        }
        if (r.playing) {
            if (r.members.size() < 2) {
                r.playing = false;
                broadcast(r, "*** Con it hon 2 nguoi, van choi bi huy.");
            } else {
                // giu dung nguoi dang den luot sau khi danh sach thay doi
                if (idx < r.turn) {
                    r.turn--;
                } else if (idx == r.turn) {
                    if (r.turn >= r.members.size()) r.turn = 0;
                    broadcast(r, "=> Luot cua " + players.get(r.members.get(r.turn)));
                }
            }
        }
        capNhatDanhSach();
    }

    // 5. Bat dau van choi (doan so 1..100)
    static void start(SocketAddress from) throws IOException {
        Room r = rooms.get(inRoom.get(from));
        if (r == null) { gui(from, "Ban chua vao phong."); return; }
        if (!r.owner.equals(from)) { gui(from, "Chi chu phong moi duoc START."); return; }
        if (r.playing) { gui(from, "Van choi dang dien ra."); return; }
        if (r.members.size() < 2) { gui(from, "Can it nhat 2 nguoi de bat dau."); return; }
        r.secret = 1 + rd.nextInt(100);
        r.playing = true;
        r.luot = 0;
        r.turn = r.members.indexOf(r.owner); // chu phong doan truoc
        broadcast(r, "=== BAT DAU! Doan so tu 1 den 100. Dung: GUESS <so> ===\n"
            + "=> Luot cua " + players.get(r.members.get(r.turn)));
        capNhatDanhSach();
    }

    // 6. Dong bo trang thai: moi luot doan gui cho ca phong, doan theo luot
    static void guess(SocketAddress from, String arg) throws IOException {
        Room r = rooms.get(inRoom.get(from));
        if (r == null || !r.playing) { gui(from, "Chua co van choi nao dang dien ra."); return; }
        int so;
        try {
            so = Integer.parseInt(arg);
        } catch (NumberFormatException e) {
            gui(from, "Vui long nhap so nguyen tu 1 den 100.");
            return;
        }
        if (so < 1 || so > 100) {
            gui(from, "Vui long nhap so tu 1 den 100.");
            return;
        }
        SocketAddress dangDoan = r.members.get(r.turn);
        if (!dangDoan.equals(from)) {
            gui(from, "Chua den luot cua ban. Dang la luot cua " + players.get(dangDoan) + ".");
            return;
        }

        String ten = players.get(from);
        r.luot++;
        if (so == r.secret) {
            scores.merge(ten, 1, Integer::sum);
            save();
            luuLichSu(r, ten);
            r.playing = false;
            broadcast(r, "*** " + ten + " doan " + so + ": DUNG! (luot thu " + r.luot
                + ") " + ten + " +1 diem, tong " + scores.get(ten));
            broadcast(r, "=== KET THUC VAN. Chu phong go START de choi tiep ===");
            capNhatDanhSach();
            capNhatXepHang();
        } else {
            r.turn = (r.turn + 1) % r.members.size();
            broadcast(r, ten + " doan " + so + ": so bi mat "
                + (so < r.secret ? "LON HON" : "NHO HON") + " (luot " + r.luot + ")\n"
                + "=> Luot cua " + players.get(r.members.get(r.turn)));
        }
    }

    static void listPlayers(SocketAddress from) throws IOException {
        String rn = inRoom.get(from);
        if (rn == null) {
            StringBuilder sb = new StringBuilder("Nguoi choi online (" + players.size() + "):");
            for (String n : players.values()) sb.append(" ").append(n);
            gui(from, sb.toString());
            return;
        }
        Room r = rooms.get(rn);
        StringBuilder sb = new StringBuilder("Phong '" + rn + "':");
        for (SocketAddress m : r.members) {
            sb.append(" ").append(players.get(m));
            if (m.equals(r.owner)) sb.append("(chu phong)");
        }
        gui(from, sb.toString());
    }

    static String roomsText() {
        if (rooms.isEmpty()) return "Chua co phong nao. Go CREATE <ten> de tao.";
        StringBuilder sb = new StringBuilder("Danh sach phong:");
        for (Room r : rooms.values()) {
            sb.append("\n  ").append(r.name).append(" - ").append(r.members.size())
              .append(" nguoi - ").append(r.playing ? "dang choi" : "dang cho");
        }
        return sb.toString();
    }

    static void listRooms(SocketAddress from) throws IOException {
        gui(from, roomsText());
    }

    // 7. Bang xep hang
    static String rankText() {
        List<Map.Entry<String, Integer>> ds = new ArrayList<>(scores.entrySet());
        ds.sort((a, b) -> b.getValue() - a.getValue());
        StringBuilder sb = new StringBuilder("BANG XEP HANG:");
        int i = 1;
        for (Map.Entry<String, Integer> e : ds) {
            if (i > 10) break;
            sb.append("\n  ").append(i++).append(". ").append(e.getKey())
              .append(" - ").append(e.getValue()).append(" diem");
        }
        return sb.toString();
    }

    static void quit(SocketAddress from) throws IOException {
        dropPlayer(from);
        gui(from, "Tam biet!");
    }

    // ---------- Tu dong day cap nhat cho client giao dien ----------
    static void capNhatDanhSach() throws IOException {
        String t = roomsText();
        for (SocketAddress a : new ArrayList<>(watchers))
            if (players.containsKey(a)) gui(a, t);
    }

    static void capNhatXepHang() throws IOException {
        String t = rankText();
        for (SocketAddress a : new ArrayList<>(watchers))
            if (players.containsKey(a)) gui(a, t);
    }

    // ---------- Luu / doc ket qua ----------
    static void save() throws IOException {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, Integer> e : scores.entrySet())
            lines.add(e.getKey() + "," + e.getValue());
        Files.write(Paths.get(FILE), lines, StandardCharsets.UTF_8);
    }

    static void load() throws IOException {
        Path f = Paths.get(FILE);
        if (!Files.exists(f)) return;
        for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
            String[] t = line.split(",");
            if (t.length == 2) scores.put(t[0], Integer.parseInt(t[1].trim()));
        }
        System.out.println("Da doc " + scores.size() + " ket qua tu " + FILE);
    }

    // Ghi them 1 dong vao lichsu.txt: thoi gian,phong,nguoi thang,so bi mat,so luot,diem
    static void luuLichSu(Room r, String nguoiThang) throws IOException {
        String gio = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
        String dong = gio + "," + r.name + "," + nguoiThang + "," + r.secret + "," + r.luot + ",+1";
        Files.write(Paths.get(HISTORY), Arrays.asList(dong), StandardCharsets.UTF_8,
            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    static void lichSu(SocketAddress from) throws IOException {
        Path f = Paths.get(HISTORY);
        if (!Files.exists(f)) { gui(from, "Chua co van dau nao duoc luu."); return; }
        List<String> all = Files.readAllLines(f, StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder("LICH SU VAN DAU (toi da 10 van gan nhat):");
        for (int i = Math.max(0, all.size() - 10); i < all.size(); i++) {
            String[] t = all.get(i).split(",");
            if (t.length == 6)
                sb.append("\n  ").append(t[1]).append(" - ").append(t[2]).append(" thang, so bi mat ")
                  .append(t[3]).append(", ").append(t[4]).append(" luot (").append(t[5])
                  .append(" diem) luc ").append(t[0]);
        }
        gui(from, sb.toString());
    }

    // ---------- Gui goi tin ----------
    static void gui(SocketAddress to, String msg) throws IOException {
        byte[] d = msg.getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(d, d.length, to));
    }

    static void broadcast(Room r, String msg) throws IOException {
        for (SocketAddress m : r.members) gui(m, msg);
    }
}
package GAME_UDP;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Client giao dien (Swing) cho tro choi doan so UDP. Dung chung GameServer. */
public class GameGUI extends JFrame {
    static final int PORT = 9890;

    DatagramSocket socket;
    InetAddress server;
    boolean daDangNhap = false;

    JTextField txtHost = new JTextField("localhost", 9);
    JTextField txtName = new JTextField(9);
    JButton btnLogin = new JButton("Dang nhap");
    JLabel lblStatus = new JLabel("Chua dang nhap");

    DefaultListModel<String> roomModel = new DefaultListModel<>();
    JList<String> lstRooms = new JList<>(roomModel);
    JTextField txtRoom = new JTextField();
    JButton btnCreate = new JButton("Tao phong");
    JButton btnJoin = new JButton("Vao phong");
    JButton btnLeave = new JButton("Roi phong");
    JButton btnRefresh = new JButton("Lam moi");
    JButton btnPlayers = new JButton("Nguoi choi");

    JTextArea txtLog = new JTextArea();
    JTextField txtGuess = new JTextField();
    JButton btnGuess = new JButton("Doan");
    JButton btnStart = new JButton("Bat dau van");

    JTextArea txtRank = new JTextArea("BANG XEP HANG\n(bam Xep hang de xem)");
    JButton btnRank = new JButton("Xep hang");
    JButton btnHistory = new JButton("Lich su");
    JLabel lblTurn = new JLabel("Luot: -");

    public GameGUI() {
        super("Tro choi doan so - UDP");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(900, 520);
        setLocationRelativeTo(null);

        // ---- Phia tren: ket noi / dang nhap ----
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("IP server:"));
        top.add(txtHost);
        top.add(new JLabel("Ten:"));
        top.add(txtName);
        top.add(btnLogin);
        top.add(lblStatus);
        add(top, BorderLayout.NORTH);

        // ---- Ben trai: phong ----
        JPanel left = new JPanel(new BorderLayout(4, 4));
        left.setBorder(BorderFactory.createTitledBorder("Phong choi"));
        left.setPreferredSize(new Dimension(210, 0));
        lstRooms.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        left.add(new JScrollPane(lstRooms), BorderLayout.CENTER);
        JPanel leftBottom = new JPanel(new BorderLayout(4, 4));
        leftBottom.add(txtRoom, BorderLayout.NORTH);
        JPanel grid = new JPanel(new GridLayout(3, 2, 4, 4));
        grid.add(btnCreate);
        grid.add(btnJoin);
        grid.add(btnLeave);
        grid.add(btnRefresh);
        grid.add(btnPlayers);
        leftBottom.add(grid, BorderLayout.CENTER);
        left.add(leftBottom, BorderLayout.SOUTH);
        add(left, BorderLayout.WEST);

        // ---- O giua: dien bien tro choi ----
        JPanel center = new JPanel(new BorderLayout(4, 4));
        center.setBorder(BorderFactory.createTitledBorder("Dien bien tro choi"));
        txtLog.setEditable(false);
        txtLog.setLineWrap(true);
        txtLog.setWrapStyleWord(true);
        lblTurn.setFont(lblTurn.getFont().deriveFont(Font.BOLD, 14f));
        center.add(lblTurn, BorderLayout.NORTH);
        center.add(new JScrollPane(txtLog), BorderLayout.CENTER);
        JPanel guess = new JPanel(new BorderLayout(4, 4));
        guess.add(new JLabel("Doan so (1-100): "), BorderLayout.WEST);
        guess.add(txtGuess, BorderLayout.CENTER);
        JPanel gbtn = new JPanel(new GridLayout(1, 2, 4, 4));
        gbtn.add(btnGuess);
        gbtn.add(btnStart);
        guess.add(gbtn, BorderLayout.EAST);
        center.add(guess, BorderLayout.SOUTH);
        add(center, BorderLayout.CENTER);

        // ---- Ben phai: bang xep hang ----
        JPanel right = new JPanel(new BorderLayout(4, 4));
        right.setBorder(BorderFactory.createTitledBorder("Xep hang"));
        right.setPreferredSize(new Dimension(230, 0));
        txtRank.setEditable(false);
        right.add(new JScrollPane(txtRank), BorderLayout.CENTER);
        JPanel rbtn = new JPanel(new GridLayout(1, 2, 4, 4));
        rbtn.add(btnRank);
        rbtn.add(btnHistory);
        right.add(rbtn, BorderLayout.SOUTH);
        add(right, BorderLayout.EAST);

        setGameEnabled(false);

        // ---- Su kien ----
        btnLogin.addActionListener(e -> dangNhap());
        txtName.addActionListener(e -> dangNhap());
        btnCreate.addActionListener(e -> lenhPhong("CREATE"));
        btnJoin.addActionListener(e -> lenhPhong("JOIN"));
        btnLeave.addActionListener(e -> send("LEAVE"));
        btnRefresh.addActionListener(e -> send("ROOMS"));
        btnPlayers.addActionListener(e -> send("PLAYERS"));
        btnStart.addActionListener(e -> send("START"));
        btnRank.addActionListener(e -> send("RANK"));
        btnHistory.addActionListener(e -> send("HISTORY"));

        // Tin nhip tim: bao cho server biet client con song
        new javax.swing.Timer(5000, e -> { if (daDangNhap) send("PING"); }).start();
        btnGuess.addActionListener(e -> doan());
        txtGuess.addActionListener(e -> doan());
        lstRooms.addListSelectionListener(e -> {
            String s = lstRooms.getSelectedValue();
            if (s != null) txtRoom.setText(s.split(" - ")[0]);
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (daDangNhap) send("QUIT");
                dispose();
                System.exit(0);
            }
        });
    }

    void setGameEnabled(boolean on) {
        for (JComponent c : new JComponent[] { lstRooms, txtRoom, btnCreate, btnJoin,
                btnLeave, btnRefresh, btnPlayers, txtGuess, btnGuess, btnStart, btnRank, btnHistory })
            c.setEnabled(on);
    }

    // ---------- Gui lenh len server ----------
    void send(String msg) {
        try {
            if (socket == null) return;
            byte[] d = msg.getBytes(StandardCharsets.UTF_8);
            socket.send(new DatagramPacket(d, d.length, server, PORT));
        } catch (IOException e) {
            log("Loi gui: " + e.getMessage());
        }
    }

    void dangNhap() {
        String ten = txtName.getText().trim();
        if (ten.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Hay nhap ten.");
            return;
        }
        try {
            if (socket == null) {
                server = InetAddress.getByName(txtHost.getText().trim());
                socket = new DatagramSocket();
                Thread nhan = new Thread(this::nhanTin);
                nhan.setDaemon(true);
                nhan.start();
            }
            send("LOGIN " + ten);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Khong ket noi duoc: " + e.getMessage());
        }
    }

    void lenhPhong(String lenh) {
        String phong = txtRoom.getText().trim();
        if (phong.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Hay nhap hoac chon ten phong.");
            return;
        }
        send(lenh + " " + phong);
    }

    void doan() {
        String so = txtGuess.getText().trim();
        if (!so.isEmpty()) send("GUESS " + so);
        txtGuess.setText("");
        txtGuess.requestFocus();
    }

    // ---------- Nhan tin tu server (luong rieng) ----------
    void nhanTin() {
        try {
            while (true) {
                byte[] data = new byte[2048];
                DatagramPacket p = new DatagramPacket(data, data.length);
                socket.receive(p);
                String msg = new String(data, 0, p.getLength(), StandardCharsets.UTF_8);
                SwingUtilities.invokeLater(() -> xuLy(msg));
            }
        } catch (IOException e) {
            // socket da dong
        }
    }

    void xuLy(String msg) {
        if (msg.startsWith("BANG XEP HANG")) {
            txtRank.setText(msg);
        } else if (msg.startsWith("Danh sach phong") || msg.startsWith("Chua co phong")) {
            capNhatPhong(msg);
        } else if (msg.startsWith("Ban chua dang nhap") && daDangNhap) {
            // Server da xoa nguoi choi (mat ket noi qua lau): cho dang nhap lai
            daDangNhap = false;
            setGameEnabled(false);
            txtName.setEnabled(true);
            txtHost.setEnabled(true);
            btnLogin.setEnabled(true);
            lblStatus.setText("Mat ket noi - hay dang nhap lai");
            lblTurn.setText("Luot: -");
            log("*** Phien dang nhap da het han, hay dang nhap lai.");
        } else {
            log(msg);
            if (msg.startsWith("Dang nhap thanh cong")) {
                daDangNhap = true;
                setGameEnabled(true);
                txtName.setEnabled(false);
                txtHost.setEnabled(false);
                btnLogin.setEnabled(false);
                lblStatus.setText("Nguoi choi: " + txtName.getText().trim());
                setTitle("Tro choi doan so - " + txtName.getText().trim());
                send("WATCH"); // server tu dong day danh sach phong / xep hang
                send("RANK");
            }
            // Hien thi nguoi dang den luot
            int i = msg.indexOf("=> Luot cua ");
            if (i >= 0) {
                String ten = msg.substring(i + 12).split("\n")[0].trim();
                boolean toi = ten.equals(txtName.getText().trim());
                lblTurn.setText(toi ? "DEN LUOT BAN - hay doan so!" : "Luot cua: " + ten);
                lblTurn.setForeground(toi ? new Color(0, 130, 0) : Color.DARK_GRAY);
            }
            if (msg.contains("KET THUC VAN") || msg.contains("van choi bi huy")
                    || msg.startsWith("Ban da roi phong")) {
                lblTurn.setText("Luot: -");
                lblTurn.setForeground(Color.DARK_GRAY);
            }
        }
    }

    void capNhatPhong(String msg) {
        roomModel.clear();
        for (String line : msg.split("\n"))
            if (line.startsWith("  ")) roomModel.addElement(line.trim());
    }

    void log(String s) {
        txtLog.append(s + "\n");
        txtLog.setCaretPosition(txtLog.getDocument().getLength());
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new GameGUI().setVisible(true));
    }
}
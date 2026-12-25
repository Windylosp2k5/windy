# Vũ đài Tic Tac Toe

Game cờ 3 × 3 cho hai người chơi, có đăng nhập bằng biệt danh, tạo và tham gia phòng, đồng bộ bàn cờ, bảng xếp hạng và lịch sử kết quả.

## Chạy trong VS Code

1. Cài Node.js phiên bản 18 trở lên.
2. Mở thư mục dự án bằng VS Code.
3. Mở Terminal và chạy `npm start`.
4. Mở http://localhost:3000 trong trình duyệt.

Để chơi thử với hai người trên cùng máy, mở thêm cửa sổ ẩn danh và đăng nhập bằng biệt danh khác. Trên mạng LAN, người thứ hai mở địa chỉ IP của máy chạy game với cổng 3000, ví dụ `http://192.168.1.10:3000`.

Người thứ nhất tạo phòng. Người thứ hai chọn phòng đang chờ rồi bấm Tham gia. X đi trước. Bấm Rời phòng để quay lại sảnh.

Kết quả được lưu trong `results.json` sau khi kết thúc một trận. Bảng xếp hạng tính theo số trận thắng của từng biệt danh. Phòng và phiên đăng nhập tồn tại trong bộ nhớ khi máy chủ chạy. Đăng nhập dùng biệt danh, phù hợp cho bản demo chơi thử.

## Các tệp chính

- `server.js` quản lý phòng, lượt chơi và kết quả.
- `index.html`, `style.css`, `app.js` tạo giao diện và cập nhật trạng thái mỗi giây.

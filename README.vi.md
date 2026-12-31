# Portal Launcher

[English](README.md) · **Tiếng Việt**

Màn hình chính gọn nhẹ cho PlayStation Portal chạy Android. Làm riêng cho nút bấm và màn hình rộng của Portal, hoàn toàn miễn phí.

![Màn hình chính](docs/portal-home-vi.jpg)

> [!IMPORTANT]
> Launcher này dành cho Portal **đã cài Android bằng [Q-HEN của Andy Nguyen (TheOfficialFloW)](https://github.com/TheOfficialFloW/Q-HEN)**. Nó không mở khóa máy và không cài Android giúp bạn. Hãy làm theo hướng dẫn của Q-HEN trước, rồi mới cài launcher này.

## Có gì

- **Một hàng app**, app mở gần nhất đứng đầu. Hai mục: Trò chơi và Đa phương tiện.
- **Thư viện** chứa mọi app. Bạn tự chọn app nào hiện ở màn chính.
- **Màn chào** có giờ và ngày khi máy bật lên ở màn chính.
- **Điều khiển nhanh**: âm lượng, độ sáng, Bluetooth, Wi-Fi, tiếng khi bấm, rung tay cầm.
- **Ảnh nền**: theo màu của app, năm cảnh có sẵn, hoặc ảnh của bạn.
- **Ảnh đại diện** ở góc trên: chọn một con mèo hoặc ảnh của bạn.
- **Báo pin** khi còn 20% và khi sạc đầy, lúc bạn đang ở màn chính.
- **Tiếng Việt và tiếng Anh**, theo ngôn ngữ của máy.

App chỉ khoảng 100 KB, không cần đăng nhập, không quảng cáo và không có quyền vào mạng. Không có gì chạy nền nên lúc để yên gần như không tốn pin.

## Demo

| Thư viện | Màn chào |
| :---: | :---: |
| ![Thư viện](docs/portal-library-vi.jpg) | ![Màn chào](docs/portal-welcome-vi.jpg) |

| Điều khiển nhanh | Chọn ảnh nền |
| :---: | :---: |
| ![Điều khiển nhanh](docs/quick-vi.jpg) | ![Chọn ảnh nền](docs/backgrounds-vi.jpg) |

### Các kiểu nền

| Hoàng hôn | Núi đêm |
| :---: | :---: |
| ![Hoàng hôn](docs/portal-sunset.jpg) | ![Núi đêm](docs/portal-mountains.jpg) |
| **Cực quang** | **Tinh vân** |
| ![Cực quang](docs/portal-aurora.jpg) | ![Tinh vân](docs/portal-nebula.jpg) |

Các app trong ảnh chỉ để minh họa, không đi kèm launcher. Bạn cài app nào thì app đó hiện ra.

## Cài đặt

Không cần ADB, không cần máy tính.

1. Trên Portal, mở [bản mới nhất](https://github.com/kyozxx/Portal-Launcher/releases/latest) và tải `Portal-Launcher.apk`.
2. Mở file vừa tải và cài. Android có thể hỏi cho phép cài app từ trình duyệt, bạn đồng ý.
3. Vào **Cài đặt > Ứng dụng > Ứng dụng mặc định > Ứng dụng màn hình chính**, chọn **Portal Launcher**.

Màn chào không cần bật gì thêm, nó tự có khi launcher là màn hình chính.

Muốn quay lại như cũ, chọn lại màn hình chính cũ ở đúng chỗ đó, hoặc gỡ launcher.

### Tùy chọn

- **Độ sáng:** mở Điều khiển nhanh, bấm Độ sáng và cho phép một lần.
- **Bỏ màn khóa khi máy ngủ lúc đang ở app khác:** chỗ đó là màn khóa của Android. Muốn tắt, vào **Cài đặt > Bảo mật > Khóa màn hình**, chọn **Không có**. Khi đó bấm nút nguồn là vào thẳng, kể cả lúc lỡ tay.
- **App Remote Play tự mở mỗi lần bật màn hình:** tay cầm của Portal nối lại qua USB mỗi lần máy thức, có app tự mở khi thấy tín hiệu đó. Cài thêm `Quiet-Pad.apk` ở cùng trang tải. Nếu Android hỏi dùng app nào cho thiết bị USB, chọn **Không tự mở app** và **Luôn chọn**.

## Nút bấm

| Nút | Tác dụng |
| :--- | :--- |
| X | Mở |
| Tròn | Quay lại |
| Tam giác, hoặc Home khi đang ở màn chính | Điều khiển nhanh |
| Options, hoặc giữ vào app | Menu app: nơi hiện, thông tin, gỡ app |
| L1 / R1 | Trò chơi / Đa phương tiện |
| Lên | Thanh trên: điều khiển nhanh, cài đặt, ảnh đại diện |

Chạm màn hình cũng dùng được ở mọi chỗ.

## Cần biết

- Đã thử trên PlayStation Portal đời đầu, chạy Q-HEN và Android 15.
- Màu đèn tay cầm chỉ đổi được bằng ô Light Bar của Q-HEN. Điều khiển nhanh hiện màu đang dùng và mở giúp thanh công cụ.
- Cần Android 11 trở lên.

## Tự dựng

Cần JDK (11 trở lên), Android build-tools 36.0.0 và platform `android-35`. Không dùng Gradle hay thư viện ngoài.

```bash
export ANDROID_HOME=/duong/dan/android-sdk JAVA_HOME=/duong/dan/jdk
./build.sh            # out/portal-home.apk
./quiet-pad/build.sh  # quiet-pad/out/padquiet.apk
```

## Ghi công

- [Q-HEN](https://github.com/TheOfficialFloW/Q-HEN) của Andy Nguyen (TheOfficialFloW), nhờ có nó Portal mới chạy được Android. Portal Launcher là dự án riêng, không chứa mã của Q-HEN.
- Portal Launcher do [Kyozx](https://github.com/kyozxx) làm.

## Giấy phép

[GPL-3.0](LICENSE). Bạn được dùng, sửa và chia sẻ. Nếu chia sẻ bản đã sửa thì phải công khai mã nguồn bản đó.

Đây là dự án cá nhân, không liên quan và không được Sony bảo trợ. PlayStation là nhãn hiệu của Sony Interactive Entertainment. Tên và biểu tượng khác thuộc về chủ của chúng. Bạn tự chịu trách nhiệm khi sử dụng.

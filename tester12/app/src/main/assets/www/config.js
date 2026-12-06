// =====================================================================
//  DÁN CẤU HÌNH FIREBASE CỦA ANH VÀO ĐÂY (xem README, bước 2)
//  Firebase Console > Project settings > Your apps > Web app > SDK setup
// =====================================================================
window.FIREBASE_CONFIG = {
  apiKey: "AIzaSyB2nhI7UY2-J_BaQYjIubNHqNYsJefZm-g",
  authDomain: "testersfreevn.firebaseapp.com",
  projectId: "testersfreevn",
  storageBucket: "testersfreevn.firebasestorage.app",
  messagingSenderId: "140949714290",
  appId: "1:140949714290:web:84c7c17b6ccb0531ad99eb"
};

// Đăng nhập bằng Google: dán "Web client ID" (xem README, bước 1b).
// Để trống "" thì app chỉ hiện đăng nhập bằng email.
window.GOOGLE_WEB_CLIENT_ID = "140949714290-g4p17vg5ddvsosackciaalutk01rrbrm.apps.googleusercontent.com";

// Nhóm Google chung của cộng đồng: mỗi người vào nhóm 1 lần, mỗi chủ app thêm nhóm
// này vào mục Người thử nghiệm trên Play Console 1 lần -> ai cũng test được app của nhau.
window.COMMUNITY_GROUP = {
  email: "12testersfree@googlegroups.com",
  link: "https://groups.google.com/g/12testersfree"
};

// Sao ⭐: mỗi lần test xong +5; cập nhật app lên bản mới +5 thêm.
// Sao dùng để mở ô đăng app thứ 2 (50), 3 (100), 4 (150).
window.STARS = {
  test: 5,
  upd: 5
};

// Package của chính app này (nút "Đánh giá trên Google Play")
window.OUR_PACKAGE = "vn.tester12.free";

// Tài khoản quản trị (Phong) cho mục "Liên hệ chúng tôi" ở Hồ sơ:
// bấm vào mở chat 1-1 với Phong trong app (không cần gửi email).
// ĐÂY LÀ UID FIREBASE, KHÔNG PHẢI EMAIL. Lấy ở 1 trong 2 chỗ:
//  - Firebase Console > Authentication > Users > trananhphongtb@gmail.com > User UID, hoặc
//  - Firestore > collection "apps" > doc bất kỳ của Phong > trường ownerUid.
// Để trống "" thì bấm vào mục liên hệ chỉ hiện thông báo, không mở chat.
window.ADMIN_UID = "VKD3L2WGnVSZo9wVicj3IFgW3LG3";
window.ADMIN_NAME = "Phong";

// Mã phiên bản của app (đồng bộ với versionCode trong app/build.gradle).
// Khi mở app, app so sánh số này với latestVersionCode trong Firestore (config/app):
// nếu có bản mới hơn thì hiện thông báo yêu cầu cập nhật ngay.
window.APP_VERSION_CODE = 25;

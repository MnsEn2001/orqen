# กติกาส่งงาน / Delivery

- เมื่อส่งมอบงาน Android ที่บิลด์ได้ APK ให้ใช้ ZIP แบบบีบอัดมาตรฐาน (Deflate) เช่น `Orqen-1.1.71-APK.zip` ข้างในมีไฟล์ APK ที่บิลด์และตรวจแล้ว ไม่เปลี่ยนนามสกุล APK เป็น ZIP และไม่แก้ APK ข้างในหลังลงลายเซ็น
- ส่ง **APK ZIP** และ **Source ZIP** แยกกัน เพื่อให้เลือกดาวน์โหลดเฉพาะที่ต้องใช้ ตรวจ ZIP ว่าเปิดและแตกได้ และ SHA-256 ของ APK หลังแตกตรงกับต้นฉบับที่ตรวจลายเซ็นแล้ว
- แจ้งเลขเวอร์ชัน ขนาด ZIP จริง และวิธีใช้: ดาวน์โหลด → แตก ZIP → เปิดไฟล์ APK เพื่อติดตั้ง ห้ามรับประกันว่าดาวน์โหลดจะเร็วขึ้นมาก เพราะตัว APK บีบอัดมาแล้ว
- ถ้าไม่มี APK ที่ผ่านการตรวจ ให้บอกว่าไม่ได้บิลด์หรือบิลด์ไม่ผ่านตามจริง อย่านำ APK จากงานเก่ามาแทน สำหรับงานเว็บหรือซอร์สเกมที่ไม่ได้ส่งเป็น Android ให้ส่ง ZIP ของผลงานนั้นตามขอบเขตงาน ไม่ต้องสร้าง APK เพื่อให้ครบรูปแบบ
- Do not upload signing keys, credentials, local settings, or raw private logs in either archive.

## Startup smoke test
- Before handing back a direct APK, run `./gradlew :app:testOnlineReleaseUnitTest --tests 'com.orqen.harness.ui.MainStartupRegressionTest'` against the release variant. A successful build alone does not exercise ViewModel creation on Android's immediate Main dispatcher or a first launch with existing projects.

## เลขเวอร์ชัน / Version numbering

- เมื่อเลข patch จะขึ้น 100 ให้เพิ่ม minor แล้วเริ่ม patch ที่ 0 เช่น `1.1.99 → 1.2.0` ไม่ออกชื่อรุ่น `1.1.100`. Android `versionCode` ต้องเพิ่มต่อเนื่องเสมอ รวมถึงเมื่อเปลี่ยน minor.

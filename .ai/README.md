# Orqen Harness — AI handoff

อ่าน `STATUS.md` → `ISSUES.md` → `CHANGES.md` → `VERIFICATION.md` ก่อนแก้โค้ด กติกาก่อนเริ่มแก้และก่อนส่งงานอยู่ใน [AGENTS.md](../AGENTS.md) ที่รากซอร์ส เอกสารนี้เป็นบริบทของโปรเจกต์ ไม่ใช่ผลตรวจสอบการรันรอบปัจจุบัน

Start with `STATUS.md` for the current release and next task, then `ISSUES.md` for a reproduction and acceptance criteria. `CHANGES.md` records shipped changes; `VERIFICATION.md` separates automated tests, desktop tests and real handset reports.

- ตรวจซอร์สและ diff ล่าสุดก่อนลงมือ อย่าเอาซอร์สเก่าใน GitHub มาทับงานภายในเครื่อง
- หลังแก้งาน อัปเดตสถานะ ปัญหา ไฟล์ที่แก้ และผลทดสอบจริงในไฟล์ที่เกี่ยวข้อง อย่าลบประวัติปัญหาที่แก้แล้ว
- ห้ามเก็บ API keys, signing keys, รหัสผ่าน, ข้อมูลบัญชี, private URLs หรือบันทึกแชตดิบไว้ที่นี่
- `.ai/` มีไว้ส่งต่อซอร์ส ไม่ใช่ส่วนหนึ่งของตัวตรวจการทำงานหรือไฟล์เกมที่ควรรัน

## การส่งผลงาน / Delivery

ก่อนส่งงานที่มีไฟล์ APK ให้อ่าน [.ai/DELIVERY.md](DELIVERY.md): ส่ง APK ที่บิลด์และตรวจแล้วเป็น ZIP แบบบีบอัด แยกจาก Source ZIP.

ก่อนเปลี่ยนระบบ build, preview, verifier, queue หรือเพิ่มประเภทใหม่ ให้อ่าน [Workspace Workflows](../docs/architecture/WORKSPACE_WORKFLOWS.md) และทดสอบข้ามประเภทตามรายการที่ระบุ

- การเลือกหลายรายการเพื่อย้าย/คัดลอกในแท็บไฟล์: [Workspace file transfers](../docs/architecture/WORKSPACE_FILE_TRANSFERS.md).

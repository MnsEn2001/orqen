# สถาปัตยกรรม Workspace Workflows

คู่มือนี้เป็นจุดเริ่มต้นสำหรับคนและ AI ที่จะแก้ Orqen ต่อ เป้าหมายคือ **ไฟล์อยู่ร่วมกันได้ แต่ระบบที่รันงานและหลักฐานว่าเสร็จต้องไม่ปนกัน** ระบบเกม เว็บ และ Android ใช้แชท ตัวจัดการไฟล์ และ Git ร่วมกันได้ โดยไม่มีสิทธิ์สลับประเภทการทำงานเอง

## จุดเริ่มอ่าน

1. อ่าน [AGENTS.md](../../AGENTS.md), [.ai/STATUS.md](../../.ai/STATUS.md), [.ai/ISSUES.md](../../.ai/ISSUES.md) และ [.ai/VERIFICATION.md](../../.ai/VERIFICATION.md) ก่อนแก้
2. ตรวจซอร์สล่าสุด ประเภทที่เจ้าของเลือก และโฟลเดอร์รากที่เปิดจริง ตรวจ Git remote/branch/HEAD หากงานแตะ Git ไม่เอาไฟล์จากรีโปเก่ามาทับงานค้าง
3. แสดงแผนก่อนแก้โค้ด: ระบุระบบที่ต้องแก้ จุดที่จะไม่แตะ เกณฑ์ตรวจ และวิธีรับมือหากเครื่องมือหายหรือบิลด์ล้ม แล้วลงมือกับไฟล์จริง ไม่แก้แค่ prompt

## เส้นทางที่ใช้จริง

```text
Project ID + selected root + saved category
    -> WorkspaceWorkflowBinding
    -> WorkspaceBuildLane (selection and registry)
    -> WorkspaceWorkflow (resolved targets + operation owner)
         | android-app: APK, optional GitHub Actions, source repair
         | game: Godot check / browser game / explicit APK export
         | website: browser preview / website checks
         | general: files; no specialized build
    -> platform-specific tool and its own evidence
    -> project/chat UI and saved result (after checking owner again)
```

การเดาจากไฟล์ใช้เพื่อช่วยโปรเจกต์เก่าที่ไม่ได้เลือกประเภทเองเท่านั้น ใช้เฉพาะโฟลเดอร์ที่เลือก ตัวอย่างเช่น Android ที่มี HTML และ project.godot เป็น asset ยังคงเป็น Android ส่วนโปรเจกต์เว็บที่มี Gradle เป็นตัวอย่างไม่ส่งเข้า Android Actions โปรเจกต์ที่เลือก “ทั่วไป” เองจะไม่เริ่มงานเฉพาะประเภทแม้ว่าจะมีไฟล์เหล่านั้น

| สายงาน | จุดแก้โค้ด | สิ่งที่นับว่าเสร็จ |
| --- | --- | --- |
| Android app (`android-app`) | `workflow/android/AndroidWorkflow.kt` เรียก `workflow/packaging/GradleApkTarget.kt` เพื่อตรวจ Gradle root; `ApkWorkflowAction.kt` ตัดสินคำสั่ง; `cloud/CloudBuildEngine.kt` ประสาน Git/Actions/ดาวน์โหลด | ผล run/attempt ของ repo, branch, workflow และ commit ที่ตรงกับงาน และ APK ที่ตรวจแล้ว การ build ผ่านไม่ใช่ผลทดสอบบนเครื่อง |
| เกม (`game`) | `workflow/game/GameWorkflow.kt` เป็นเจ้าของเป้าหมาย; `runtime/GameProjectMarkers.kt`, `ManagedGodotVerification.kt`, `game/` สำหรับ Godot | แยกผล static, import, headless, gameplay และ export ตามจริง Godot headless ผ่านไม่ได้แปลว่ากราฟิกหรือเกมเพลย์ผ่าน |
| เว็บ (`website`) | `workflow/website/WebsiteWorkflow.kt`, `browser/`, `runtime/WebsiteProjectMarkers.kt` | หน้าและเส้นทางที่ขอเปิดได้ หรือ build/test ของเว็บส่งผลจริง ใช้หลักฐานหน้าเว็บ ไม่ใช้ APK |
| ทั่วไป (`general`) | เครื่องมือไฟล์เดิมและ managed session | ตรวจตามงานจริง ไม่แจก engine, APK หรือ publisher เพราะชื่อไฟล์ |

**กติกาเกม APK:** เกมที่มีเป้าหมายส่งออกจึงใช้ backend แพ็ก APK ได้เมื่อผู้ใช้เลือก การส่งออกยังเป็นงานเกม ไม่รับการเริ่ม Android App build หลังแชทหรือ AI ซ่อมซอร์สจาก Android Actions โดยอัตโนมัติ หากใช้ Actions เพื่อแพ็กเกมโดยตรง ยังตรวจลายเซ็นและ artifact ตามจริง ตัวตรวจ Gradle ที่แชร์กันอยู่ใน `workflow/packaging/` เกมไม่ต้อง import ตัวตัดสินงาน Android app

## ขอบเขตและการกู้คืน

- แชทหลักและงานรันคู่ขนานส่งประเภทที่เลือกเข้าตัวเอเจนต์ ณ จุดเริ่มงาน ไม่ให้โมเดลตัดสินใหม่จากข้อความหรือไฟล์ที่บังเอิญเจอ เมื่อซอร์สเปลี่ยน ให้ตรวจว่าความสามารถของระบบเดิมเกิดขึ้นแล้วหรือยัง เช่น Gradle root เพิ่งถูกสร้าง ไม่สลับประเภทของงานกลางคัน
- `MainViewModel.refreshProjectFiles` และ workspace รองใช้ route เดียวกันสร้างไอคอน ไม่ใช้ลำดับ if ของ UI มาเดาว่าเว็บหรือเกม การตรวจ Godot ใน Managed ตรวจสิทธิ์เรียกตามสายงานทั้งตอนแสดงเครื่องมือและตอนเรียกจริง
- ก่อนใช้ผล async ให้เทียบ binding อีกครั้ง: Project ID, root, category, ธงเลือกเอง และ game APK ID เปลี่ยนชื่อแสดงผลได้โดยไม่ทำให้งานเปลี่ยนเจ้าของ การส่งต่อ UI ข้ามแชทต้องเทียบ Chat ID ด้วย งาน GitHub ใช้ข้อมูลบัญชี, repo, branch, commit, workflow, run และ attempt ของงาน
- Cloud observation ไม่ถือคิวแชท และไม่ได้ให้สิทธิ์ publish ให้บันทึกผลเมื่อ workspace, บัญชี, repo และสถานะเดิมยังตรงเท่านั้น สำหรับ Android repair ใช้ error จากขั้นที่ล้มจริง ไม่ลดเกณฑ์ทดสอบหรือเปลี่ยนคีย์เพื่อให้ผ่าน ไม่ทำซ้ำข้อผิดพลาดเดิมหรือปลอมความคืบหน้า
- ขั้นแก้ไฟล์ ขั้น compile/preview และขั้นทดสอบจริงต้องแยกหลักฐาน เมื่อขัดข้องให้บันทึกขั้นที่เสร็จ เหตุที่หยุด และงานถัดไป อย่ารันซ้ำงานแก้ไฟล์ที่มีผลยืนยันแล้ว หรือขึ้นว่าสำเร็จจากข้อความสรุปอย่างเดียว

## เพิ่มระบบที่ 4 โดยไม่กระทบ 3 ระบบเดิม

1. กำหนดรหัสคงที่ ไม่ใช้ชื่อแสดงผลเป็นกุญแจ เช่น `desktop-app` และเพิ่มหมวดที่บันทึกได้ใน `model/Models.kt` กับหน้าสร้าง/นำเข้าโครงการ ถ้ารุ่นเก่าไม่รู้จักประเภทใหม่ ให้เปิดไฟล์ได้แบบทั่วไป แต่ไม่สั่งบิลด์เอง
2. เขียนตัวตรวจและ runner ของระบบใหม่ใน package ของมันเอง รับ root จาก binding ไม่ค้นทั้งโทรศัพท์หรือสลับโฟลเดอร์เอง ลงทะเบียนใน `WorkspaceBuildLane.Registry` ที่จุดประกอบระบบ เพิ่ม mapping ของประเภทไปยังรหัสเฉพาะครั้งเดียว ไม่เพิ่มเงื่อนไข desktop ใน Android/Game/Web runner
3. เปิดเฉพาะความสามารถที่ระบบมีจริง เช่น build binary หรือ preview ระบุหลักฐานผ่านของตัวเอง ถ้าจำเป็นต้องใช้ toolchain ร่วม ให้ส่งผ่าน adapter ชัดเจนเหมือนเกม export APK ไม่คืน Android route แทนระบบใหม่
4. ต่อ UI ให้ใช้ route และ job scope เดียวกัน เพิ่ม tests สำหรับประเภทใหม่, ประเภทไม่รู้จัก, ชื่อคล้ายกัน, workspace ผสม และผลเก่าหลังสลับโปรเจกต์
5. รัน regression ของ Android / Game / Web ทั้งสาม ไม่ใช่แค่ระบบใหม่ และอัปเดตเอกสารกับหลักฐานก่อนส่ง

ทะเบียนนี้เป็น **จุดต่อในซอร์สแอป** ไม่ใช่การติดตั้งปลั๊กอินปฏิบัติการจาก ZIP หรือรันโค้ดที่ผู้ใช้ไม่ได้เลือก

## ลำดับพัฒนาต่อและขอบเขตรุ่นนี้

1. เส้นทางแยกแล้วตั้งแต่เลือกโปรเจกต์ถึงการอ่าน capability, ทางเข้า APK, Managed verifier, ไอคอน และการตรวจผล Actions. ใช้ข้อมูลโปรเจกต์เดิม ไม่มีการย้ายประวัติ โฟลเดอร์ กุญแจ หรือค่าบัญชี
2. แยกตัวรันและการเล่นผลต่อจากหน้าจอเพิ่ม: สร้าง Android/Game/Web job store ตาม `project + root + lane + job` แยกจากสถานะชั่วคราวของ ViewModel รองรับกู้คืนหลัง process death โดย reconcile ก่อน replay ตอนนี้ Android packaging ยังมีตัวรัน foreground และ cloud job เดิม ไม่รับประกัน build/installer หลายตัวพร้อมกัน
3. ทดสอบหน้างานสามสายกับมือถือเครื่องจริง: เปิด Android A ขณะเกม B ตรวจ headless และเว็บ C เปิด preview; ปิดเปิดแอปกลางงาน ตรวจผลดาวน์โหลดและ UI ไม่ปนกัน; ทดสอบ Actions ที่ล้มแล้วซ่อมจาก workflow ที่กำหนดเอง และ APK signer ไม่เปลี่ยน
4. เพิ่มระบบถัดไปด้วยสัญญาข้อ 1–5 ด้านบน ก่อนพิจารณาแยก Gradle modules จริง อย่าย้ายโค้ดขนาดใหญ่หรือทำ schema migration โดยไม่มีกรณีทดสอบสำหรับข้อมูลรุ่นก่อน

อ้างอิงสถานะที่ทดสอบจริงใน [.ai/VERIFICATION.md](../../.ai/VERIFICATION.md) เสมอ หากยังมีงานในข้อ 2–4 ห้ามเขียนว่าเสร็จสมบูรณ์ทั้งหมด

## ตรวจงานรอบถัดไป

รัน `bash scripts/verification/workspace-workflows.sh` ในเครื่องที่มี SDK/Gradle เพื่อตรวจ flow ของ Managed, การเลือกประเภท, Actions แบบจำลอง และ startup ของ release variant. ก่อนส่ง APK ให้ประกอบ release และตรวจลายเซ็นตาม [.ai/DELIVERY.md](../../.ai/DELIVERY.md) ด้วย สคริปต์ทดสอบนี้ไม่ใช่การติดตั้งหรือทดสอบจริงบนมือถือ

เกณฑ์ตรวจด้วยตนเอง: สร้างหรือเปิดสาม workspace ที่มีไฟล์ข้ามประเภทอยู่ด้วย เปิดหน้า A แล้วสลับ B ระหว่างกำลังโหลดผล ตรวจว่าการ์ด/ไอคอน B ไม่อ่านผล A; ขอ Godot check ใน Game แล้วเปิด Browser Preview ใน Web; ขอ Game APK export โดยเจาะจงและตรวจว่าไม่เปิด AI ซ่อม Android App. ทดสอบแต่ละผลด้วยงานและบัญชีของโปรเจกต์นั้นเท่านั้น

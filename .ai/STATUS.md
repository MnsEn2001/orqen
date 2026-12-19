# สถานะล่าสุด / Current status

## 1.2.51 — ลบหลายรายการและอัปเดตไฟล์ชื่อซ้ำ
- เลือกหลายรายการจากแท็บไฟล์แล้วเปิดรายการยืนยันก่อนลบถาวร
- ย้ายหรือคัดลอกเข้าสู่ root หรือโฟลเดอร์อื่นได้ หากชนชื่อจะขออนุมัติรวมโฟลเดอร์และแก้เฉพาะไฟล์ที่เปลี่ยน ไม่ลบไฟล์เดิมที่ไม่มีในชุดใหม่
- โคลนรีโป GitHub ว่างได้ก่อนมี commit แรก แล้วเพิ่มไฟล์ในแท็บไฟล์และ Commit & Push ด้วยตัวเอง

## 1.2.50 — ย้ายเป็นชุดและลากเพื่อเลือก
- Fix a false destination-replaced error after moving an item to root on filesystems with mutable directory timestamps. Pin the directory by its stable identity instead.
- In Files → เลือกหลายรายการ, drag the handle on the right to select a range; it follows the list across scrolling. Long press and select-shown are alternative controls.

## 1.2.49 — จัดไฟล์ในโปรเจกต์โดยไม่ติดกฎนำเข้า ZIP
- แท็บไฟล์ย้าย/คัดลอกไฟล์ตั้งค่าที่มีอยู่แล้ว เช่น `.env` หรือ `gradle.properties` ไป root หรือโฟลเดอร์ย่อยได้
- ดู [คู่มือย้าย/คัดลอก](../docs/architecture/WORKSPACE_FILE_TRANSFERS.md) สำหรับการแยกกฎของงานบนเครื่องออกจากการนำเข้าหรือส่งข้อมูล และข้อยกเว้นไฟล์ภายในโปรเจกต์

## 1.2.48 — จัดการไฟล์แบบเลือกหลายรายการ
- Files → เลือกหลายรายการ → ย้าย/คัดลอก → โฟลเดอร์ย่อยหรือ root ของโปรเจกต์นี้ ไม่ทับชื่อเดิม ไม่แตะระบบ build และไม่ push อัตโนมัติ
- ใช้ได้ทั้งหน้าปกติและหน้าที่เปิดโปรเจกต์พร้อมกัน อ่าน [วิธีใช้และเส้นทางโค้ด](../docs/architecture/WORKSPACE_FILE_TRANSFERS.md) ก่อนแก้ต่อ

Orqen 1.2.47 (2150): [ขอบเขตระบบ Android / Game / Web และคู่มือเพิ่มระบบใหม่](../docs/architecture/WORKSPACE_WORKFLOWS.md). The active and parallel workspaces share a route, with explicit separation for Game APK exports and Managed Godot verification. Check VERIFICATION.md for the delivery status.

Orqen 1.2.46 (2149): Android Actions failure diagnostics and scoped auto-build. See [build lane architecture](BUILD_LANE_ARCHITECTURE_1_2_46.md) and VERIFICATION.md.

Orqen 1.2.45 (2148): GitHub Actions is now the default Android APK build route; an explicit local opt-out is preserved. Resume can hand off a saved Android source-review/compile step to the connected build manager without reopening model work. See VERIFICATION.md for test scope.

Orqen 1.2.44 (2147): reconcile verified APK installation, scoped website/game status, GitHub connection branding, and a chat queue that follows the logical task across reconnects. See VERIFICATION.md for test scope.

Orqen 1.2.43 (2146): Files-tab pushes can hand off an exact GitHub commit to the Android Build Manager. See VERIFICATION.md for build and test scope.

Orqen 1.2.42 (2145): startup crash hotfix for the direct-release signing lineage. Installs over 1.2.39–1.2.41 without a data reset.

Orqen 1.2.41 (2144): [automatic/manual Git commit messages and an encrypted full app backup](COMMIT_AND_BACKUP_1_2_41.md).

Orqen 1.2.40 (2143): Managed recovery plans, a fourth project AI Status Recovery tab, and the latest real operation time in Activity. Uses the direct signing certificate introduced in 1.2.39.

Orqen 1.2.39 (2142) is now available as the main app, signed with the new direct-release key. This starts a new installation lineage: back up app data before removing an older differently signed package. Future direct builds must reuse the pinned certificate and the private signing recovery bundle.

Orqen 1.2.39 (2142): repository setup after ZIP and new project creation, selected-root Android/site/game workflows, project queue settlement after the final result, and Managed plan-first file operations.

Orqen 1.2.38 (2141): local file and folder upload conflict choices, safer ZIP project intake, GitHub account visibility and filters, and confirmation for revoking edit approval. Direct APKs must use the same manual certificate as the 1.2.37 (2140) clean-install Main release.

Orqen 1.2.37 (2140): the main app APK was built and verified under a new manual signing key. It is not a Preview APK and cannot replace the old-key installation in place. The release archive is separate from source. See the verification entry for scope.

Android build follow-up: fixed the misplaced Android-only repository-creation guard exposed by full Kotlin compilation. The visible Manual GitHub link/verification path remains type independent.

1.2.37 source candidate: [separate workspace lanes and Android Actions handoff](WORKSPACE_BUILD_LANES_1_2_37.md). Focused JVM tests passed; APK build and handset verification blocked.

1.2.36 source candidate: [GitHub account picker](GITHUB_ACCOUNTS_1_2_36.md). No APK has been built or signed.

1.2.35: [กู้ขั้นตรวจซอร์สที่ค้างโดยไม่เริ่มแผนใหม่](MANAGED_OPENING_INSPECTION_1_2_35.md).

1.2.34: [ทำงาน Managed ต่อเมื่อชนเพดานสะสมเดิม](MANAGED_CONTINUOUS_RUN_1_2_34.md).

1.2.33: [อัปโหลดโฟลเดอร์ตรงเข้าแท็บไฟล์](WORKSPACE_FOLDER_UPLOAD_1_2_33.md).

1.2.32: [ไฟล์ ZIP ขนาดใหญ่และการอัปโหลดโฟลเดอร์](LARGE_ASSET_IMPORT_1_2_32.md).

1.2.31: [เลือกโปรเจกต์ที่ใช้ MCP ได้](PROJECT_MCP_ACCESS_1_2_31.md).

1.2.30: [เครื่องมือ Orqen สำหรับโมเดลบัญชี](ACCOUNT_TOOL_BRIDGE_1_2_30.md).

1.2.29: [สิทธิ์สูงสุดสำหรับผลตรวจโค้ดและการลบไฟล์ที่กู้คืนได้](FULL_PROJECT_EVIDENCE_1_2_29.md).

1.2.28: [ยึดผู้ให้บริการที่เลือกใหม่เป็นหลัก](PROJECT_PROVIDER_PRECEDENCE_1_2_28.md).

1.2.27: [คอมมิตและพุชจากแท็บไฟล์ของแต่ละโปรเจกต์](SCOPED_FILES_PUSH_1_2_27.md).

1.2.26: [ทำต่อข้างปุ่มส่งด้วยผู้ให้บริการเดิมและแจ้งเตือนแยกตามโปรเจกต์](PINNED_RESUME_AND_PROJECT_NOTICES_1_2_26.md).

1.2.25: [บันทึกก่อนพักและปุ่มทำต่อ](SAVED_WORK_RESUME_1_2_25.md).

1.2.24: [สถานะสดอยู่ในการ์ดโปรเจกต์เดียว](LIVE_PROJECT_CARD_1_2_24.md).

1.2.23: [สร้างและนำเข้าโปรเจกต์ระหว่างที่อีกโปรเจกต์ทำงาน](WORKSPACE_PROVISIONING_1_2_23.md).

1.2.22: [รับหลักฐาน Godot ให้ตรงขั้นในแผน](GODOT_VERIFIER_PLAN_1_2_22.md).

1.2.21: [แถบพื้นที่ทำงานร่วมกันและป้ายงานค้างจากแผนจริง](WORKSPACE_NAVIGATION_AND_PENDING_PLANS_1_2_21.md).

1.2.20: [หน้าไฟล์ แนบไฟล์ และสถานะสดแยกตามโปรเจกต์](INDEPENDENT_FILES_AND_LIVE_CARDS_1_2_20.md).

1.2.19: [แก้ไฟล์ต้นฉบับขนาดใหญ่แบบเจาะจง](LARGE_EXACT_EDIT_1_2_19.md).

1.2.18: [พิมพ์สั่งงานหลายโปรเจกต์พร้อมกันและยืนยันก่อนใช้ Provider ซ้ำ](PARALLEL_PROJECT_CHAT_1_2_18.md).

1.2.17: [รับเสียงหลัง AI ตอบและหน้าต่างเลือกโมเดลกลางจอ](CALL_LISTENING_AND_PICKER_1_2_17.md).

1.2.16: [แชทและสายใช้ทางส่งงานและสิทธิ์เดียวกัน](UNIFIED_CHAT_CALL_1_2_16.md).

1.2.15: [คำตอบธรรมชาติและตรวจงานเก่าโดยไม่รันซ้ำ](ASSISTANT_PRESENTATION_1_2_15.md).

1.2.14: [จำบริบทสายก่อนและฟังคำปลุกต่อขณะพัก](CALL_CONTINUITY_1_2_14.md).

1.2.13: [ตรวจงานค้างและทำต่อจากสายของแชทต้นทาง](BOUND_CALL_RESUME_1_2_13.md).

1.2.12: [สายโปรเจกต์ใช้สิทธิ์และส่งงานเข้าแชทต้นทาง](PROJECT_CALL_CHAT_1_2_12.md).

1.2.11: [กู้การรับคำปลุกหลังย่อสาย](CALL_STANDBY_1_2_11.md) และแจ้งข้อจำกัดเครื่องมือของ Antigravity.

1.2.10: [ตั้งคำปลุกและพูดแทรกในสาย AI](VOICE_WAKE_AND_INTERRUPT_1_2_10.md).

1.2.9: [ตรวจสถานะเข้าสู่ระบบ Antigravity แยกจากโหลดโมเดล](ANTIGRAVITY_STATUS_1_2_9.md).

1.2.8: [ชื่อโปรเจกต์จาก GitHub และค้นหาด้วยชื่อ](GIT_PROJECT_NAMES_1_2_8.md).

1.2.7: [เลือกผู้ให้บริการและโมเดลร่วมกันใน Global Chat และ Call](GLOBAL_PROVIDERS_1_2_7.md).

1.2.6: [สิทธิ์ร่วมและงานจากสาย AI ในแชทโปรเจกต์](VOICE_WORKFLOW_1_2_6.md).

1.2.5: [เมนูเครื่องมือด้านบนของพื้นที่ทำงาน](WORKSPACE_TOOLS_1_2_5.md).

1.2.4: [การ์ดพื้นที่ทำงานและป้ายสถานะแบบสบายตา](WORKSPACE_STATUS_1_2_4.md).

1.2.3: [ไอคอนโปรเจกต์แสดงตามประเภทที่บันทึก](PROJECT_TOOLBAR_1_2_3.md).

1.2.2: [ยืนยันประเภทโปรเจกต์ ZIP และผูกรีโป GitHub เดิม](ZIP_GITHUB_1_2_2.md).

1.2.1: [ตัวเลือกผู้ให้บริการ AI แยกตามโปรเจกต์](PROJECT_PROVIDER_CHOOSER_1_2_1.md) พร้อมกลุ่มบัญชี, API และ Custom.

1.2.0: [พูดแทรก Global Call ขณะที่เปิดลำโพง](VOICE_BARGE_1_2_0.md) และคงตัวแก้ Antigravity ของ 1.1.100.

1.1.100: [Antigravity direct Google login](ANTIGRAVITY_LOGIN_1_1_100.md). Official CLI 1.5.31 replaces 1.5.20; Android handset verification remains open.

1.1.99 ต่อจาก 1.1.98: [ปุ่มลอยเหนือเนื้อหาและการเรียกชื่อในสาย Global Call](GLOBAL_CALL_1_1_99.md).

อัปเกรดต่อจาก 1.1.97: [แก้ Antigravity Google OAuth](ANTIGRAVITY_OAUTH_1_1_98.md) และ [Settings Registry สำหรับ Global AI](SETTINGS_CONTROL_1_1_98.md). แยกผลจากเครื่องจริงและผลบิลด์ใน VERIFICATION.md.

อัปเกรดต่อจาก 1.1.96: [Provider ต่อโปรเจกต์ สายลอย และ Workspace 1.1.97](PROJECT_PROVIDERS_1_1_97.md).

กำลังปิดงานต่อจาก 1.1.95: ดู [ขอบเขตและ acceptance ของ 1.1.96](SCOPED_EXECUTION_1_1_96.md) แยกจากผลบน Android และ Apexie จริง

กำลังปิดงานต่อจาก 1.1.94: ดู [ขอบเขตและ acceptance ของ 1.1.95](FOLLOW_THROUGH_1_1_95.md). แยกผลอัตโนมัติออกจาก Android/Apexie จริง.


อัปเดต: 16 ธันวาคม 2026 (เวลาไทย)

| รายการ | สถานะ |
|---|---|
| แอป | Orqen Harness สำหรับ Android; `com.orqen.harness`, ARM64 |
| APK ล่าสุดที่บิลด์และตรวจลายเซ็น | 1.2.15 (versionCode 2117) |
| ตัวอย่างสำหรับทดสอบ | Kyzer Pixel เป็นโปรเจกต์เกมแยกต่างหาก ไม่ใช่ซอร์สของตัวแอป |
| Godot บนโทรศัพท์ | ผู้ใช้ยืนยันว่า 1.1.70 เปิดและเล่นเกมได้จริง และ Headless import + 120-frame main-scene smoke test ผ่าน |
| แผนงาน AI | 1.1.84 ตั้งเพดานโทเคนสะสมและ Context แยกกันระหว่างงาน Managed ได้ |
| งานถัดไป | ทดสอบ Apexie แบบจับคู่, ยืนยันเสียงและหน้าจอจริงบน Android และขยายขอบเขตเครื่องมือที่ยังขาด |
| สถานะงานแก้ล่าสุด | 1.2.15: ซ่อนข้อความภายในและตรวจงานเดิมก่อนทำต่อ |

ก่อนแก้ Orqen ให้อ่าน `AGENTS.md` และ `.ai/README.md`; อัปเดตประวัติ สถานะ ปัญหา และผลทดสอบก่อนส่งงานกลับ

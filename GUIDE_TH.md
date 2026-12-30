# คู่มือตั้งค่าและเพิ่มอัลบั้มบน GitHub (MP3 Album)

แอปนี้จะอ่านรายชื่ออัลบั้มจากไฟล์ `catalog.json` บน GitHub โดยอัตโนมัติ ผู้สร้างสามารถเพิ่มหรืออัปเดตอัลบั้มได้โดย **ไม่ต้องติดตั้งแอปใหม่**

---

## 1. วิธีแก้ค่า `CATALOG_URL` ในแอป

เปิดไฟล์เพียงไฟล์เดียว:
`app/src/main/java/com/example/AppConfig.kt`

แล้วเปลี่ยนค่า `CATALOG_URL` ให้เป็นลิงก์ Raw ของไฟล์ `catalog.json` บน GitHub ของคุณ:

```kotlin
object AppConfig {
    const val CATALOG_URL =
        "https://raw.githubusercontent.com/ชื่อผู้ใช้ของคุณ/ชื่อ-repo/main/catalog.json"
}
```

> **ข้อสำคัญ:** ต้องใช้ลิงก์ `raw.githubusercontent.com` (ไม่ใช้ลิงก์หน้าเว็บ `github.com/.../blob/...`)

---

## 2. วิธีสร้าง Repo และอัปโหลด `catalog.json` บน GitHub

1. สร้าง Repository แบบ **Public** บน GitHub (เช่น `prompt_mp3`)
2. อัปโหลดไฟล์ `catalog.json` (ดูตัวอย่างจากไฟล์ `catalog.json` ในโปรเจกต์นี้) ไปไว้ที่หน้าหลักของ branch `main`
3. คัดลอกลิงก์แบบ Raw: กดที่ไฟล์ `catalog.json` บน GitHub -> กดปุ่ม **Raw** -> คัดลอก URL ไปใส่ใน `AppConfig.kt`

---

## 3. วิธีเตรียมไฟล์ `.rar` ของแต่ละอัลบั้ม

1. รวมไฟล์เพลง `.mp3` ไว้ในโฟลเดอร์เดียว
2. แนะนำให้ตั้งชื่อไฟล์เพลงมีตัวเลขนำหน้า เพื่อให้แอปเรียงลำดับถูกต้อง เช่น:
   - `01-ชื่อเพลงแรก.mp3`
   - `02-ชื่อเพลงที่สอง.mp3`
   - `10-ชื่อเพลงที่สิบ.mp3`
3. ใส่รูปปกอัลบั้มชื่อ `cover.jpg` หรือ `cover.png` (ถ้าไม่มีรูป แอปจะใช้รูปแรกที่พบ หรือรูปโน้ตเพลงเริ่มต้น)
4. บีบอัดเป็นไฟล์ **`.rar`** (รองรับเฉพาะ **RAR4** และ **RAR5** โดยแอปตรวจชนิดไฟล์จาก magic bytes ไม่ใช่นามสกุลหรือ URL)
   - **ไม่รองรับ** ไฟล์ `.zip` สำหรับการดาวน์โหลดใหม่ (อัลบั้มที่ดาวน์โหลดไว้ในเครื่องก่อนหน้านี้ยังคงเล่นได้ตามปกติ)
   - รองรับชื่อไฟล์ภาษาไทยแบบ Unicode
   - **ไม่รองรับ** ไฟล์ RAR ที่ตั้งรหัสผ่าน หรือไฟล์ RAR แบบหลายพาร์ต (`.part1.rar`, `.r00`, ...)
5. อัปโหลดไฟล์ขึ้น GitHub Releases (แนะนำสำหรับไฟล์ใหญ่) หรือ Google Drive / โฮสต์ที่ให้ **ลิงก์ดาวน์โหลดตรง** (ไม่ใช่หน้าเว็บ HTML)

> **หมายเหตุเรื่องเครื่อง:** เพื่อลดขนาด APK แอปนี้รวมเฉพาะไลบรารี native สำหรับ `arm64-v8a` เท่านั้น

---

## 4. วิธีเพิ่มอัลบั้มใหม่ (ไม่ต้องติดตั้งแอปใหม่)

1. แก้ไขไฟล์ `catalog.json` บน GitHub โดยเพิ่มรายการใหม่ใน `"albums"`:

```json
{
  "id": "album-003",
  "title": "อัลบั้มชุดใหม่",
  "artist": "ชื่อศิลปิน",
  "version": 1,
  "zipUrl": "https://drive.google.com/file/d/FILE_ID/view",
  "coverUrl": "https://raw.githubusercontent.com/USERNAME/REPO/main/covers/album-003.jpg"
}
```

กฎของข้อมูล:
- ชื่อฟิลด์ลิงก์ยังคงใช้ **`zipUrl`** เหมือนเดิมเพื่อความเข้ากันได้กับไฟล์ `catalog.json` เดิม แต่ไฟล์ปลายทางต้องเป็นไฟล์ `.rar` (RAR4/RAR5)
- `id` ต้องไม่ซ้ำกัน และใช้ได้เฉพาะ `a-z`, `A-Z`, `0-9`, `-`, `_`
- `artist`, `coverUrl`, `version` ไม่ใส่ก็ได้ (ค่าเริ่มต้นของ `version` คือ `1`)
- `zipUrl` ต้องเป็นลิงก์ดาวน์โหลดไฟล์ `.rar` โดยตรง (รองรับลิงก์ Google Drive แบบ `/file/d/ID/view`, `/open?id=ID`, `/uc?id=ID` โดยจะแปลงเป็นลิงก์ตรงพร้อม `confirm=t` อัตโนมัติ)
- หากรายการไหนข้อมูลผิดพลาด แอปจะข้ามเฉพาะรายการนั้นโดยไม่ล่ม

2. กด **Commit changes** บน GitHub
3. เปิดแอปหรือดึงหน้าจอลงเพื่อรีเฟรช อัลบั้มใหม่จะขึ้นป้าย **ใหม่** และผู้ใช้กดดาวน์โหลดได้เองทันที

> หมายเหตุ: GitHub Raw CDN อาจใช้เวลาประมาณ 1–5 นาทีกว่าไฟล์ที่แก้ไขใหม่จะอัปเดตให้ทุกเครื่องเห็น

---

## 5. วิธีออกอัปเดตเพลงให้อัลบั้มเดิม

1. อัปโหลดไฟล์ `.rar` ตัวใหม่ (แนะนำตั้งชื่อเวอร์ชันใหม่ เช่น `album-001-v2.rar`)
2. ใน `catalog.json` ให้แก้ `zipUrl` เป็นไฟล์ใหม่ และเพิ่มค่า `version` ให้สูงกว่าเดิม (เช่นจาก `1` เป็น `2`)
3. ผู้ใช้ที่เคยดาวน์โหลดอัลบั้มนั้นไว้จะเห็นปุ่ม **อัปเดต** และสามารถกดอัปเดตเองได้
4. แอปจะไม่ลบเพลงชุดเก่าจนกว่าไฟล์ใหม่จะดาวน์โหลดและแตกไฟล์สำเร็จครบ 100%

---

## 6. คีย์เซ็น APK (GitHub Secrets)

Workflow ต้องมี Secret ชื่อ `DEBUG_KEYSTORE_BASE64` ถ้าไม่มี build จะหยุดพร้อมข้อความ error

สร้างคีย์ครั้งเดียวด้วย PowerShell (ทำนอกโฟลเดอร์โปรเจกต์):

```powershell
cd $HOME
keytool -genkeypair -keystore mp3album-debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\mp3album-debug.keystore")) | Set-Clipboard
```

จากนั้นไปที่ Settings → Secrets and variables → Actions → New repository secret แล้ววางค่า

เก็บไฟล์คีย์สำรองไว้ ห้ามอัปขึ้น repo

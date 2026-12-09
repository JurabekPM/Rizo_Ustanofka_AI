# Rizo Ustanofka AI loyiha qaydi

## Vazifa va amaldagi holat

Rizo ustano‘vka xodimlariga do‘kondagi tovar nomlarini ovozdan kiritish, matnni tekshirish va ro‘yxatni Excelga chiqarishda yordam beradi. Ilova o‘zbek tilida. Ovoz yozish tugmasi bosib turiladi, qo‘yib yuborganda yozuv Rizo Server orqali VoiceLab’ga yuboriladi. Yozuvni qayta yuborishda mavjud vositalar bir xil so‘rov yoki ish identifikatoridan foydalanadi.

Kodni Codex’dagi ishchi nusxada o‘zgartiramiz. Android Studio nusxasida Studio’ning mahalliy sozlamalari va ishlaydigan server konfiguratsiyasi bor. 2026-12-09 kuni tekshirilgan manba va konfiguratsiya fayllari ikki nusxada mos keldi. Rizo uchun GitHub va Studio nusxasini ulash holati quyida qayd etiladi.

## Arxitektura chegaralari

| Vazifa | Hozirgi fayllar | Keyingi o‘zgarishlar uchun joy |
|---|---|---|
| Tovar modeli, saqlash va eksport | `RizoData.kt`, `RizoViewModel.kt`, `ExcelExport.kt` | Tovar modeli va repository shartnomasi `domain`da. JSON hamda Excel formatlari `data`da. |
| Ovoz yozish va matnga aylantirish | `AudioCapture.kt`, `RizoData.kt`, `RizoViewModel.kt` | Ovozga tegishli shartnoma `domain`da. Android yozgichi, HTTP so‘rovlari, qayta urinish va tashqi javobni o‘girish `data` yoki platforma qatlamida. |
| Ekran, ruxsatlar va holat | `MainActivity.kt`, `RizoViewModel.kt`, `RizoScreen.kt`, `InventoryAppBar.kt`, `VoiceInterface.kt`, `ui/theme` | `presentation` holat va ekranlarni saqlaydi. Android ruxsatlari Activity yoki ekranning Android kirish nuqtasida boshqariladi. |
| VoiceLab bilan ulanish | `server/server.mjs`, `windows/RizoServer.cs` | Node server API kaliti va tashqi so‘rovlarni boshqaradi. Windows ilovasi lokal serverni ishga tushiradi va uning holatini ko‘rsatadi. |

Hozir ViewModel `ProductStore`, `TranscriptionClient` va `AudioCapture`ni bevosita yaratadi. Birinchi arxitektura refaktorida repository shartnomalari va konstruktor orqali bog‘lashni kerakli oqimdan boshlaymiz. Hilt kabi DI vositasi alohida ehtiyoj bo‘lsa baholanadi. Paketlarga ajratishda mavjud `products.json` sxemasi, tovar identifikatorlari, o‘zbekcha yozuvni tozalash va Excel natijasi regressiya testlari bilan tekshiriladi.

## GitHub va sinovlar

- Kelishilgan tartib `origin/master` → `codex/…` branch → draft PR → GitHub’dagi merge → Studio’dagi `master`ni fast-forward yangilash. Kundalik qoidalar [AGENTS.md](../AGENTS.md)da.
- Rizo’ning asosiy repozitoriysi — [JurabekPM/Rizo_Ustanofka_AI](https://github.com/JurabekPM/Rizo_Ustanofka_AI). Dastlabki tekshiruvda Studio nusxasida Git metadata yo‘q edi.
- [Rizo CI](../.github/workflows/android-ci.yml) `master`ga PR va push kelganda debug APK, release APK, release bundle, Android unit test va release lintni hamda server testlarini bajaradi. GitHub runner’da loyiha talab qiladigan Android SDK 37.1 va build vositalari alohida o‘rnatiladi.
- Samsung’da 2026-12-09 kuni ro‘yxatni surish, ixcham shaffof AppBar, kichrayadigan yumaloq vizual va pastki ovoz kapsulasi tekshirildi. Ovozdan chiqqan matn tahrirlash oynasida ko‘rildi. APK yangilangandan keyin saqlangan tovarlar ro‘yxati tekshirildi.
- Serverning 5 ta avtomatik testi 2026-12-09 kuni o‘tdi.
- Debug APK yig‘ildi va Android’ning 7 ta unit testi 2026-12-09 kuni ishchi nusxada o‘tdi.
- Release APK va AAB yig‘ildi. `:app:lintRelease` 2026-12-09 kuni ishchi nusxada muvaffaqiyatli yakunlandi.

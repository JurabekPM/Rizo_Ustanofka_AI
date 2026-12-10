# Rizo Ustanofka AI loyiha qaydi

## Vazifa va amaldagi holat

Rizo ustano‘vka xodimlariga do‘kondagi tovar nomlarini qo‘lda yoki ovozdan kiritish, matnni tekshirish va har bir ustanovkani Excelga chiqarishda yordam beradi. Ustanovkalar telefonning Room bazasida saqlanadi. Ovoz yozishdan keyin yakuniy matn Rizo Server orqali VoiceLab’dan olinadi.

Kodni Codex’dagi ishchi nusxada o‘zgartiramiz. Android Studio nusxasida Studio’ning mahalliy sozlamalari va ishlaydigan server konfiguratsiyasi bor. 2026-12-09 kuni tekshirilgan manba va konfiguratsiya fayllari ikki nusxada mos keldi. Rizo uchun GitHub va Studio nusxasini ulash holati quyida qayd etiladi.

## Arxitektura chegaralari

| Vazifa | Hozirgi fayllar | Keyingi o‘zgarishlar uchun joy |
|---|---|---|
| Ustanovkalar, tovarlar va eksport | `products/domain`, `products/data`, `presentation/RizoViewModel.kt` | Room har bir ustanovka tovarlarini alohida saqlaydi. Birinchi ochilishda eski `products.json` yozuvlari «Oldingi ro‘yxat»ga ID va tartibi bilan ko‘chiriladi. XLSX faqat tanlangan ustanovkadan yoziladi. |
| Ovoz yozish va matnga aylantirish | `voice/domain`, `voice/data`, `presentation/RizoViewModel.kt` | `domain` yozuv va transkripsiya shartnomalarini, davom ettirish va matnni tozalash qoidalarini belgilaydi. `data` MediaRecorder, HTTP javobi va vaqtinchalik xatodagi avtomatik qayta urinishni boshqaradi. |
| Ekran, ruxsatlar va holat | `presentation`, `presentation/ui`, `presentation/ui/theme`, `MainActivity.kt` | ViewModel ekran holati va xabarlarni boshqaradi. Android kirish nuqtasi ruxsatlar, fayl tanlagichi va ViewModel bog‘liqliklarini ulaydi. |
| Rizo Server orqali transkripsiya | `server/domain`, `server/data`, `server/presentation`, `server/server.mjs` | `domain` yuborish va natijani so‘rash amallarini belgilaydi. `data` VoiceLab’ga audio yuboradi va javobini o‘qiydi. `presentation` Android mijozining HTTP so‘rovlariga javob beradi. `server.mjs` qatlamlarni ulaydi va tinglovchilarni ishga tushiradi. |
| Rizo Server’ni Windows’da ishga tushirish | `windows/RizoServer.cs` | Windows ilovasi lokal serverni ishga tushiradi va uning holatini ko‘rsatadi. |

`RizoApplication` Android platformasiga bog‘liq implementatsiyalarni ulaydi. Activity factory orqali tovar repository’si, eksport xizmati, ovoz yozgichi va transkripsiya amalini ViewModel’ga beradi. Birga kelgan saqlash amallari bitta repository ichida navbat bilan bajariladi. Avvalgi `products.json` fayli, tovar identifikatorlari va qatorlar tartibi saqlanadi.

Ovoz muvaffaqiyatli yuborilgach, Rizo Server bergan transkripsiya ID’si joriy yozuv bilan saqlanadi. Natija olish uzilib qolsa, **Qayta yuborish** shu ID bo‘yicha davom etadi. Yuborishning o‘zi uzilsa, avvalgi audio va so‘rov identifikatori bilan qayta yuboriladi. Xato turlari `domain`da qiymat sifatida belgilanadi, ularning o‘zbekcha yozuvlari `presentation`da tanlanadi.

Bosh ekrandagi ovoz shari ekranning o‘z fonida chiziladi. Ovozli yozuvdan tayyor natija kelgach, matn mikrofon kapsulasi ustidagi tahrirlash oynasida ochiladi. Matnning bo‘laklab paydo bo‘lishi va yog‘du Compose’da boshqariladi. Tahrirlash va saqlash uchun to‘liq natija ishlatiladi. Mikrofon kapsulasi va tahrirlash oynasi ro‘yxat ustidagi xira shisha qatlamini ulashadi.

Server manzili **Server sozlamalari**dan almashtiriladi. Ovoz yozuvi va uning qayta yuborilishi bir xil serverga bog‘lanadi. Debug APK mahalliy IPv4 manzillari uchun HTTP’ga ruxsat beradi. Release APK HTTPS manzilini qabul qiladi. Server manzili tovarlar bazasidan alohida saqlanadi.

Windows dasturi server holatidagi Wi-Fi manzilidan QR kod yaratadi. Android ilovasi QR’dan manzilni tanib, **Server sozlamalari** dagi maydonni to‘ldiradi. Manzil **Saqlash** bilan qo‘llanadi. QR’da VoiceLab kaliti saqlanmaydi.

## GitHub va sinovlar

- Kelishilgan tartib `origin/master` → `codex/…` branch → draft PR → GitHub’dagi merge → Studio’dagi `master`ni fast-forward yangilash. Kundalik qoidalar [AGENTS.md](../AGENTS.md)da.
- Rizo’ning asosiy repozitoriysi — [JurabekPM/Rizo_Ustanofka_AI](https://github.com/JurabekPM/Rizo_Ustanofka_AI). Dastlabki tekshiruvda Studio nusxasida Git metadata yo‘q edi.
- [Rizo CI](../.github/workflows/android-ci.yml) `master`ga PR va push kelganda debug APK, release APK, release bundle, Android unit test va release lintni hamda server testlarini bajaradi. GitHub runner’da loyiha talab qiladigan Android SDK 37.1 va build vositalari alohida o‘rnatiladi.
- Samsung’da 2026-12-09 kuni ro‘yxatni surish, ixcham shaffof AppBar, kichrayadigan yumaloq vizual va pastki ovoz kapsulasi tekshirildi. Ovozdan chiqqan matn tahrirlash oynasida ko‘rildi. APK yangilangandan keyin saqlangan tovarlar ro‘yxati tekshirildi.
- Serverning 5 ta avtomatik testi 2026-12-09 kuni o‘tdi.
- Debug APK yig‘ildi va Android’ning 7 ta unit testi 2026-12-09 kuni ishchi nusxada o‘tdi.
- Release APK va AAB yig‘ildi. `:app:lintRelease` 2026-12-09 kuni ishchi nusxada muvaffaqiyatli yakunlandi.
- Tovarlar qatlamlarga ajratilgach, Samsung’da avvalgi `products.json` o‘zgarishsiz ochildi. Qurilmadagi uchta repository testi eski formatdagi qatorlarni o‘qish va qayta saqlashni, parallel qo‘shishlarni hamda noto‘g‘ri JSONni saqlab qolishni tekshirdi. Excel unit testi tovar kodlari, belgilar va qatorlar tartibini tekshirdi.
- Samsung’dagi **Excelga** amali orqali yaratilgan XLSX fayli saqlangan ro‘yxat bilan qator va tartib bo‘yicha solishtirildi. Barcha nomlar mos keldi va eksportdan keyin `products.json` o‘zgarishsiz qoldi. Debug APK, 7 ta Android unit testi va release lint ham o‘tdi.
- Ovoz oqimi qatlamlarga ajratilgach, Samsung’da kapsulani bosib turib olingan bitta sinov yozuvi VoiceLab’ga yuborildi. Sinovda holat so‘roviga ikki marta vaqtinchalik xato berildi. Qayta urinish ayni transkripsiya ID’sidan haqiqiy matnni oldi va audio qayta yuklanmadi. Sinov qatori qo‘shilganda avvalgi tovarlar o‘zgarishsiz qoldi. Sinovdan so‘ng telefonning Wi‑Fi buildi va serverga ulanishi tekshirildi.
- Ovoz refaktori uchun 10 ta Android unit testi, debug build, release lint va 5 ta server testi o‘tdi. Birlik testlari muvaffaqiyatsiz yuklashda o‘sha so‘rov identifikatoridan, holat xatosi yoki vaqt tugaganda o‘sha transkripsiya ID’sidan foydalanishni tekshiradi.
- Server refaktoridan keyin 7 ta server testi o‘tdi. Samsung’da bosib turib yozilgan audio haqiqiy VoiceLab’ga bir marta yuklandi. Natijani so‘rashda sinov serveri ikki marta vaqtinchalik xato qaytardi. **Qayta yuborish** orqali ayni transkripsiya ID’sidan matn olindi. Telefonning avvalgi saqlangan tovarlari tekshirildi.
- Kartasiz shar va shisha kapsula 2026-12-10 kuni Samsung’da och va to‘q mavzularda tekshirildi. Ro‘yxat surilganda ixcham AppBar ochildi. Qurilmadan eksport qilingan XLSX faylining 46 qatori saqlangan ro‘yxat bilan to‘liq mos keldi.
- Samsung’dan yuborilgan yozuv uchun VoiceLab javobi suzuvchi oynada chiqdi. Ruscha nom `uz` rejimida noto‘g‘ri tanildi. Android 10 ta unit testi, release lint va Rizo Server’ning 7 ta testi o‘tdi.
- Samsung’da suzuvchi oynani tahrirlab saqlash testi tahrirlangan nom saqlash amaliga to‘liq uzatilishini tekshirdi. Yakuniy APK o‘rnatilgach, saqlangan tovarlar fayli tekshirildi.
- Ovoz shari, yozish kapsulasi va natija oynasidagi yog‘du 2026-12-10 kuni Samsung’da och va to‘q mavzularda kuchaytirildi va tekshirildi. Bir xil surish sinovida kadr vaqti p95 och mavzuda 17 ms dan 15 ms ga, to‘q mavzuda 15 ms dan 16 ms ga o‘zgardi.
- Samsung’da bosib yozish, qo‘yib yuborish, natijani tahrirlash va Excel fayl tanlagichi tekshirildi. Ikki ovoz sinovi kompyuterdagi sinov javobi bilan bajarildi. VoiceLab aniqligi qayta o‘lchanmadi va kredit sarflanmadi. Yakuniy Wi-Fi APK o‘rnatildi va saqlangan tovarlar fayli o‘zgarishsiz qoldi.
- 2026-12-10 kuni Samsung’ga ustanovkalar APK’si o‘rnatildi. Avvalgi 58 ta tovar «Oldingi ro‘yxat»da asl fayldagi son bilan mos chiqdi va telefon odatiy Rizo Server’ga ulana oldi.
- Samsung’dagi ajratilgan nusxada ikki ustanovka, qo‘lda va ovoz bilan kiritish hamda server manzilini almashtirish tekshirildi. Qurilmadagi 7 ta testdan Room migratsiyasi va XLSX tarkibining ustanovka bo‘yicha ajralishi ham o‘tdi. Ovoz uchun bitta mahalliy javob ishlatildi va VoiceLab krediti ketmadi. Android’ning 13 ta unit testi, release lint va serverning 7 ta testi o‘tdi.
- 2026-12-10 kuni QR ko‘rsatadigan Windows EXE yig‘ildi. Ishlayotgan Wi-Fi serveridan olingan manzil EXE yaratgan QR’dan ZXing yordamida to‘liq o‘qildi. Loopback manzilida QR ko‘rsatilmasligi tekshirildi.
- Samsung Windows oynasidagi QR kodni haqiqiy kamera orqali o‘qidi. Server sozlamalarida manzil to‘ldi, saqlandi va telefon shu serverdan HTTP 200 javobini oldi. Sinovda audio yuborilmadi.
- Windows oynasining yangi ko‘rinishi 144 DPI (150%) masshtabida PerMonitorV2 bilan tekshirildi. Oynadagi QR kodi ZXing orqali amaldagi server manziliga dekodlandi. Ajratilgan serverda ishga tushirish va to‘xtatish tugmalari ishladi. Yangilangan EXE va DPI sozlamasi o‘rnatilganda amaldagi server jarayoni davom etdi va Samsung Wi-Fi orqali HTTP 200 javobini oldi.
- Windows oynasida «Ishga tushirish» yashil, «To‘xtatish» qizil rangda, jumladan nofaol holatda. Server ishlaganda logotip ustunlari navbatma-navbat o‘zgaradi va holat kartasi yumshoq yog‘dulanadi. Animatsiya server to‘xtaganda yoki oyna minimallashtirilganda tinishi tekshirildi. O‘rnatilgan EXE 150% masshtabda amaldagi server bilan sinovdan o‘tdi. Animatsiya davomida QR barqaror qoldi va undan to‘liq server manzili o‘qildi. Serverning 7 ta testi o‘tdi.
- Server ishlab turganda yoki ishga tushayotganida «Ishga tushirish» yashiriladi va «To‘xtatish» o‘ng chetga joylashadi. Server to‘xtagach tugma yana ko‘rinadi. Ishlayotgan serverga ulangan o‘rnatilgan Windows oynasida tugma yashiringani, animatsiya va QR kodi 150% masshtabda tekshirildi.
- Windows’da manzilni nusxalash tugmasi manzil qatorining o‘ng chetiga ikonka sifatida ko‘chirildi. 150% masshtabda amaldagi manzil to‘liq nusxalangani, yashil tasdiq belgisi chiqib yana nusxalash ikonkasiga qaytgani va QR kod to‘g‘ri o‘qilgani tekshirildi.
- Windows installer ichiga Node.js va Rizo server fayllari qo‘shildi. Windows’dagi ajratilgan o‘rnatishda server paketdagi Node.js orqali ishga tushdi. Oynaning X tugmasi bosilgach u fonda javob berishda davom etdi, qayta ochishda o‘sha oyna ko‘rindi va «To‘xtatish» tinglovchini yopdi. Qayta o‘rnatish hamda o‘chirish mahalliy `.env` faylini saqladi. Amaldagi server jarayoni sinov davomida ishladi.

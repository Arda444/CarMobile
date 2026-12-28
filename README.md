<img src="docs/kapak.png" width="100%" alt="CarMobile saat ekranının temsili çizimi">

# CarMobile

CarMobile, Android cihazların yatay ekranında müzik ve video kitaplığını, saati ve yolculuk bilgilerini bir araya getirir. Yola çıkmadan önce cihazındaki parçalardan bir çalma listesi hazırlayabilir, harita ve rota verilerini indirerek internet bağlantısı olmadan araç rotası hesaplayabilirsin.

> Kurulumu, medya seçimini ve rota ayarlarını araç park halindeyken tamamla. Videoları yalnızca park halindeyken izle.

## Ekranlar

| Ekran | Neler sunar? |
| --- | --- |
| **Medya kitaplığı** | Cihazdaki müzik ve videoları listeler. Arama, favoriler ve çalma listeleriyle istediğin parçaya ulaşabilirsin. |
| **Saat** | Saat ve parça bilgilerini aynı ekranda gösterir. Oynatmayı duraklatabilir, önceki veya sonraki parçaya geçebilir ve ses düzeyini ayarlayabilirsin. |
| **Yolculuk** | GPS hızını, geçen süreyi ve kat edilen mesafeyi gösterir. Yolculuk takibini duraklatabilir veya sayacı sıfırlayabilirsin. |
| **Harita ve rota** | Seçtiğin iki nokta arasındaki araç rotasını haritada gösterir. Mesafe, tahmini süre ve dönüş yönergeleri sunar. |

## İlk çalma listeni hazırla

1. Uygulamada müzik kitaplığını aç ve ses dosyalarına erişim izni ver. Video kitaplığı için uygulama içinden ayrıca izin verebilirsin.
2. Yeni bir çalma listesi oluştur veya mevcut bir listeyi seç. Kitaplıkta istediğin parçayı ara ve listeye ekle.
3. Listeden bir parça başlat ve saat ekranına geç. Aynı ekrandan müziği duraklatabilir veya karışık çalmayı seçebilirsin.

## Çevrimdışı rota hazırla

<img src="docs/rota.svg" width="100%" alt="Harita ve rota verilerini indirip çevrimdışı rota hazırlama adımları">

Harita ve rota hesabı iki ayrı veri paketi kullanır. **Harita paketi** yolları ekranda gösterir. **Rota paketi** bu yollar üzerinden iki nokta arasındaki güzergâhı hesaplar.

1. İnternet bağlantısı varken harita ekranından Türkiye haritasını indir.
2. Rota panelinden araç rotası verilerini de indir. İki indirme de tamamlanana kadar bağlantıyı açık tut.
3. Başlangıç noktasını seç. Mevcut konumunu kullanmak için konum izni ver ve GPS’i aç.
4. Haritada hedefe basılı tut ve **Rotayı hesapla** seçeneğine dokun. Mesafeyi ve tahmini süreyi kontrol et.
5. Rota bulunamazsa başlangıç ve hedef noktalarının araçla ulaşılabilen yollar üzerinde olduğunu kontrol et. Gerekirse araç park halindeyken **Rotayı yenile** seçeneğini kullan.

## Veriler ve sınırlamalar

- **Medya** — Uygulama, Android medya kitaplığında erişim izni verilen dosyaları okur. Kişisel ses ve video arşivleri bu depoda yer almaz.
- **Konum** — Canlı konum ve hız göstergesi GPS sinyaline bağlıdır. Harita indirilmiş olsa bile konum izni olmadan cihazın güncel konumu kullanılamaz.
- **Çevrimdışı kullanım** — İlk indirme ve verileri yenileme için internet gerekir. Yalnızca haritayı indirmek rota hesabı için yeterli değildir.
- **Görseller** — Bu sürümde saat ekranındaki tüm arka plan seçenekleri aynı göl manzarasını gösterir. Özgün dosyalar yerel projede kalır. Kapaktaki saat ekranı temsili bir çizimdir.

## Geliştirme

Projeyi Android Studio ile aç, Java 17 ve Android SDK 37 kurulumlarını kontrol et ve Gradle eşitlemesini çalıştır.

| Gereksinim | Sürüm |
| --- | --- |
| En düşük Android sürümü | Android 9 (API 28) |
| Hedef Android API seviyesi | 35 |
| Derleme için Android SDK | 37 |
| Java | 17 |

Arayüz Kotlin ve Jetpack Compose ile hazırlanmıştır. Medya oynatmayı Media3, yerel verileri Room, harita gösterimini Mapsforge ve rota hesabını GraphHopper yönetir.

## Yazı tipi lisansı

Barlow Condensed yazı tipinin [lisans metni](app/src/main/res/raw/barlow_condensed_license.txt) kaynaklara dahildir.

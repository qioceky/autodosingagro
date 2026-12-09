# Auto Dosing Agro Technology

Aplikasi Android untuk **SMK jurusan ATPH** (Agribisnis Tanaman Pangan dan Hortikultura):
memantau pertumbuhan tanaman serta dosis pemupukan sesuai umur tanaman.

Tampilan Beranda mengikuti referensi yang diberikan: header biru gradasi,
kartu progres pertumbuhan gelap dengan lingkaran progres, grid **Menu Utama**,
kartu kategori tanaman geser, **Aktifitas Harian**, dan navigasi bawah dengan
tombol **D** (Dosis) besar di tengah.

## Fitur

1. **Jenis Tanaman** — 8 tanaman dengan nama latin, kategori, jarak tanam &
   populasi per hektar:
   Padi, Jagung, Kedelai (tanaman pangan) dan Cabai Merah, Cabai Rawit,
   Tomat, Bawang Merah, Mentimun (hortikultura).
2. **Umur Tanaman** — fase pertumbuhan per rentang HST (Hari Setelah Tanam)
   lengkap dengan ciri & perawatannya; umur tanaman saya dihitung otomatis
   dari tanggal tanam.
3. **Dosis Pemupukan** — jadwal pupuk dasar & susulan per tanaman (kg/ha)
   + **Kalkulator Dosis**: isi jenis tanaman, umur (HST) atau tanggal tanam,
   Input kalkulator (v1.1): 1) jumlah tanaman, 2) usia tanaman (HST/tanggal tanam),
   3) cara pemupukan — Tabur / Kocor, 4) jenis pupuk (sesuai ketetapan user:
   NPK, KNO3, MKP, KCl — bisa pilih banyak), 5) musim — Kemarau / Hujan,
   plus luas petak. Hasil: dosis
   per pupuk terpilih (dari jadwal tanaman atau dosis umum), resep larutan kocor
   (gram/tanaman, ml air, total liter) & panduan cara aplikasi sesuai musim.
4. **Pantau Pertumbuhan** — tambah tanaman/petak, progres ke panen, pengingat
   pupuk berikutnya, dan log pertumbuhan (tinggi cm, jumlah daun, kondisi, catatan).

Semua data tersimpan lokal di HP. Tanpa internet, tanpa akun.

> Dosis adalah acuan umum praktik ATPH. Kebutuhan nyata menyesuaikan uji
> tanah, varietas & kondisi lahan — konsultasikan dengan guru/penyuluh setempat.

## v1.27.1

Rilis: 9 Desember 2026

### Perubahan
- Kartu Profil di Pengaturan dihapus (nama pengguna tidak lagi dipakai);
  subjudul header Beranda kembali ke tagline saja.
- Teks footer di bawah kartu Tentang Dosis (baris versi/ikon dan kredit
  foto) dihapus dari aplikasi; kredit foto tetap tercantum di README ini.
- Tombol Tes Notifikasi di kartu Pengingat Pupuk dihapus.

## v1.27.0

Rilis: 9 Desember 2026

### Perbaikan Bug
- Tombol kembali sistem kini menavigasi mundur (layar turunan → Beranda)
  dan tidak lagi keluar aplikasi.
- Notifikasi pengingat tidak berulang setiap aplikasi dibuka di hari
  pemupukan; alarm memakai jadwal exact bila izin tersedia.
- Satu data rusak tidak lagi menghapus seluruh daftar tersimpan;
  foto/ikon tanaman kustom disimpan sebagai nama resource agar aman
  setelah pembaruan aplikasi.
- Isian formulir dan posisi layar tidak hilang saat memutar HP atau
  berpindah tab.
- Semua aksi hapus kini meminta konfirmasi; menghapus petak ikut
  menghapus catatan pertumbuhan dan transaksi usahanya.
- Input desimal koma (mis. 2,5) diterima; tanggal tanam masa depan dan
  jumlah tanaman tidak valid ditolak dengan pesan yang jelas.
- Centang Aktivitas Harian tersimpan; bilah progres dummy 50% pada
  kartu Kategori Tanaman dihapus; nama pengguna tampil kembali di
  header Beranda; foto galeri dibaca hemat memori dengan rotasi EXIF.

### Perubahan
- Ikon Menu Utama selaras hijau seperti Jenis Tanaman.
- Microcopy diseragamkan: ejaan (Aktivitas, Diagnosis, thrips,
  prapanen), istilah umur tanaman, kapitalisasi label, pesan galat
  tanggal satu pola, angka desimal koma dan nama bulan Indonesia.
- Konsistensi tampilan: judul layar selaras tab, chip filter OPT
  memakai gaya chip yang sama, tombol utama biru, elevasi kartu
  seragam, keadaan kosong berikon dengan aksi, ruang bawah layar
  turunan dipangkas, kategori Hortikultura dapat dipilih untuk
  tanaman kustom, dan catatan pupuk jadwal di luar kalkulator.

## v1.26.0

Rilis: 3 Desember 2026

### Perubahan
- **Latar aplikasi hijau**: warna latar aplikasi diganti dari hijau
  sangat pucat menjadi hijau lembut yang lebih terasa (nuansa pertanian)
  di seluruh layar. Kartu-kartu tetap berwarna putih agar kontras dan
  keterbacaan teks terjaga.

## v1.25.0

Rilis: 3 Desember 2026

### Perubahan
- **Wadah ikon Menu Utama menjadi kotak membulat**: wadah ikon yang
  sebelumnya berbentuk lingkaran kini berbentuk kotak dengan sudut
  membulat (radius 16dp) menyerupai ikon aplikasi. Ukuran seragam 52dp,
  latar pastel per menu, dan ikon berwarna pekat tidak berubah.

## v1.24.0

Rilis: 3 Desember 2026

### Perubahan
- **Overlay navbar hanya di 4 fitur utama**: navbar melayang di atas
  konten hanya pada Beranda, Tanaman, Pantau, dan Pengaturan. Pada
  seluruh layar turunan (Organisme Perusak, Alur Budidaya, Jadwal Pupuk,
  Diagnosis, Detail Tanaman, Tambah Tanaman, Riwayat Notifikasi,
  Kalender, Usaha Tani) navbar disembunyikan sehingga konten tampil
  fullscreen; navigasi kembali melalui tombol kembali pada layar
  tersebut. Pada Kalkulator Dosis navbar tetap tampil dalam posisi diam.
- **Kartu Menu Utama rounded timbul**: kartu menu kini berwarna putih
  dengan bayangan lebih tegas (elevasi 6dp) sehingga terlihat terangkat
  dari latar.
- **Lingkaran ikon Menu Utama dirapikan**: lingkaran berukuran seragam
  52dp dengan latar pastel lembut per menu dan ikon berwarna pekat,
  disertai bayangan halus.

## v1.23.0

Rilis: 2 Desember 2026

### Perbaikan
- **Overlay navbar dibatasi pada 4 fitur utama**: navbar melayang di atas
  konten hanya pada Beranda, Tanaman, Pantau, dan Pengaturan. Pada
  Kalkulator Dosis dan seluruh layar turunan (Organisme Perusak, Alur
  Budidaya, Jadwal Pupuk, Diagnosis, Detail Tanaman, dan lainnya), konten
  diberi ruang bawah sehingga tidak ada tombol atau isi fitur yang
  tertutup navbar.

## v1.22.0

Rilis: 2 Desember 2026

### Perbaikan
- **Latar sekitar navbar kini transparan**: kapsul navbar benar-benar
  melayang di atas konten (overlay). Konten layar memanjang hingga ke
  bawah dan terlihat di sekitar kapsul saat digulir; seluruh daftar
  diberi ruang bawah agar item terakhir tidak tertutup kapsul.

## v1.21.0

Rilis: 2 Desember 2026

### Perubahan
- **Navbar bawah mengambang ala iOS**: bilah navigasi kini berbentuk
  kapsul putih yang melayang dengan jarak dari tepi kiri, kanan, dan
  bawah layar, sudut membulat penuh (32dp), serta bayangan lembut.
  Tombol tengah Kalkulator Dosis tetap menonjol di tengah kapsul.

## v1.20.0

Rilis: 2 Desember 2026

### Perubahan
- **Tampilan Soft Clean** (sesuai mockup A yang dipilih pengguna):
  kartu putih dengan sudut 24dp tanpa garis tepi keras (bayangan sangat
  halus), ruang dalam kartu diperlebar (padding 20dp), kotak Menu Utama
  diperbesar (120dp, sudut 24dp, tanpa border, ikon dalam lingkaran putih
  48dp), serta tombol, chip, dan kolom isian dengan sudut 14dp. Seluruh
  layar kini terasa lebih lega dan tidak sempit.

## v1.19.0

Rilis: 2 Desember 2026

### Perubahan
- **Gambar Alur Budidaya**: tinggi gambar pada kartu disesuaikan dengan
  rasio gambar (3:2). Gambar tampil utuh tanpa pemotongan berarti dan
  seluruh kartu memiliki tinggi gambar yang seragam.
- **Riwayat Notifikasi**: notifikasi pengingat pupuk yang terkirim kini
  tercatat otomatis. Ikon lonceng pada Beranda membuka layar Riwayat
  Notifikasi (tanggal, jam, judul, isi) dengan opsi penghapusan riwayat.
- **Tampilan soft**: palet warna diperlembut (biru dan hijau pastel, latar
  putih kehijauan), kartu dengan sudut 20dp, header biru gradasi lembut.
- **Judul Beranda**: sapaan pengguna diganti judul aplikasi
  "Auto Dosing Agro Technology".

### Perbaikan
- **Kinerja pada perangkat kelas bawah**: daftar panjang (OPT, Alur
  Budidaya, Tanaman, Jadwal) menggunakan kunci item stabil untuk
  mengurangi penggambaran ulang saat menggulir; build rilis kini
  menggunakan minify dan shrink resources sehingga ukuran APK lebih kecil.

## v1.18.0

- **Aktifitas Harian**: tombol **+** kini di **samping kanan judul**
  "Aktifitas Harian"; menekannya membuka **dialog** untuk mengisi catatan
  kegiatan (kolom isian di bawah daftar dihapus).
- **Jadwal Pupuk — Ringkasan & Grafik** (baru, muncul bila ada tanaman
  dipantau): angka ringkas (tanaman dipantau, masih tumbuh, selesai/lewat
  masa tanam), grafik batang **tanaman per tahap pertumbuhan**
  (awal tumbuh → siap panen → lewat masa tanam), dan grafik **status
  jadwal pemupukan** (sudah lewat / hari ini / akan datang).

## v1.17.0

Revisi dari tangkapan layar pengguna:

- **Organisme Perusak Tanaman**: tombol kategori **"Semua" dihapus** —
  sekarang hanya **Hama** dan **Penyakit**.
- **Kalkulator Dosis**: input **Umur Tanaman (HST) dihapus** — cukup isi
  **Tanggal Tanam**, usia (HST) muncul otomatis di bawahnya. Input
  **Luas Petak dihapus**; hasil dosis kini per tanaman & total larutan
  untuk jumlah tanamanmu.
- **Aktifitas Harian bisa di-custom** seperti catatan: tulis kegiatanmu
  sendiri, tambah dengan tombol Tambah, hapus dengan ikon tong sampah,
  ketuk untuk centang — tersimpan di HP (3 catatan bawaan sebagai awal).

## v1.16.1

- **Gambar & teks disesuaikan persis dokumen materi**: foto penyakit (7) dan
  alur budidaya (9) kini memakai gambar dari dokumen PENYAKIT_TANAMAN &
  ALUR_BUDIDAYA itu sendiri, sesuai urutan "Gambar 1–9" di dokumen —
  menggantikan foto pilihan Wikimedia sebelumnya. Teks gejala & langkah
  dilengkapi persis isi dokumen (kriteria bibit siap tanam, 6 kegiatan
  pemeliharaan, kriteria & indikator panen, 7 tahap pascapanen).

## v1.16.0

- **Materi Penyakit dari dokumen PENYAKIT_TANAMAN**: menu Organisme Perusak
  bagian Penyakit kini 8 entri — Antraknosa, Layu Fusarium, **Busuk Daun**,
  **Embun Tepung**, Blas Padi, **Rebah Semai**, Virus Kuning (dari dokumen,
  lengkap penyebab/gejala/pengendalian) + Hawar Daun Bakteri dipertahankan.
  Semua bergambar (3 foto baru). Ditambah kartu **Cara Mencegah Penyakit
  Tanaman** (8 langkah + prinsip PHT).
- **Materi Alur Budidaya dari dokumen ALUR_BUDIDAYA**: kini **9 tahap**
  (Pemilihan Benih, Penyemaian, Pengolahan Tanah, Pemupukan Dasar,
  Penanaman, Pemeliharaan, Pengendalian OPT, Panen, Pascapanen) — semua
  bergambar (5 foto baru) — ditambah kartu **Standar GAP** dan
  **Peralatan Budidaya**.

## v1.15.0

- **Poles tampilan clean**: semua kartu sudut 18dp dengan garis tepi halus,
  header biru sudut bawah membulat, tombol & chip konsisten 12dp, padding
  dalam kartu 16dp, judul seksi seragam 17sp, navigasi bawah lebih lembut.
  Struktur menu, warna identitas (biru + hijau) & semua fitur tetap sama.

## v1.14.1

- **Semua OPT sekarang bergambar**: ditambah foto untuk Penggerek Batang
  Padi, Walang Sangit, Thrips Cabai, Kutu Kebul, Lalat Buah & Virus Kuning
  (Wikimedia Commons CC/Public domain, kredit di Pengaturan).

## v1.14.0

- **Materi Organisme Perusak Tanaman (HAMA) diganti dari dokumen
  RINGKASAN_HAMA_PERTANIAN**: sekarang 8 hama — Wereng Batang Cokelat,
  Penggerek Batang Padi, Walang Sangit, Ulat Grayak Jagung, Thrips Cabai,
  Kutu Daun, Kutu Kebul, Lalat Buah — masing-masing dengan nama ilmiah,
  ciri identifikasi, gejala, pengendalian anjuran & catatan lapangan.
- Menu OPT ditambah materi **Cara Melakukan Pengamatan Lapangan** dan
  **Keselamatan dalam Penggunaan Pestisida** dari dokumen yang sama.
- 5 penyakit yang sudah ada tetap dipertahankan.

## v1.13.0

- **Kalkulator Dosis: jenis pupuk kini 6 sesuai dokumen** — ditambah **Urea**
  (acuan 100 kg/ha, bisa kocor faktor ×0,8) dan **SP-36** (acuan 100 kg/ha,
  khusus tabur sebagai pupuk dasar — kalkulator memberi catatan bila cara
  Kocor dipilih). Urutan daftar mengikuti dokumen: NPK, KCl, Urea, SP-36,
  KNO3, MKP. Dosis dari jadwal tanaman (mis. Urea & SP-36 di jadwal padi)
  otomatis terbaca kalkulator.

## v1.12.0

Menu Utama dipertegas sesuai dokumen sistem (SISTEM_APLIKASI_PERTANIAN):

- **Menu Utama sekarang persis 6 menu dokumen**: Jenis Tanaman, Organisme
  Perusak Tanaman, Alur Budidaya, Kalkulator Dosis, Diagnosis Tanaman,
  Pengaturan. (Jadwal Pupuk tetap bisa dibuka dari kartu Kegiatan Hari Ini
  di Beranda; Dosis Pupuk menyatu ke Kalkulator Dosis.)
- **Menu baru Organisme Perusak Tanaman**: 10 OPT utama (wereng coklat, ulat
  grayak, kutu daun, penggerek batang, lalat buah, blast, hawar daun bakteri,
  layu fusarium, antraknosa, virus kuning) — gejala, pencegahan &
  pengendalian, 7 di antaranya bergambar (Wikimedia Commons CC).
- **Menu baru Alur Budidaya**: 8 tahapan dari persiapan benih sampai
  pascapanen, 4 tahap bergambar.
- **5 tanaman baru sesuai dokumen**: Paria/Pare, Labu Madu, Semangka, Melon,
  Sawi Hijau — lengkap dengan fase pertumbuhan, jadwal pupuk, foto asli &
  kalender tanam (total 13 tanaman bawaan).
- **Diagnosis Tanaman**: tombol **Scan / Foto Tanaman Rusak** (kamera) —
  foto ditampilkan untuk dicocokkan dengan daftar gejala.
- **Beranda**: strip **Tanaman yang Sedang Diamati** (progres fase tanaman
  Pantau), dan deretan Kategori Tanaman kini **bergerak otomatis** ke kanan.
- **Notifikasi H-1 kini default menyala** (sesuai dokumen: notifikasi muncul
  1 hari sebelum waktu pemupukan).

## v1.11.0

- **Kotak Menu Utama seragam + tema tanaman**: semua kotak sekarang tinggi
  sama (108dp), latar hijau muda, garis tepi hijau, ikon di lingkaran putih
  hijau, label hijau tua tebal.
- **Kartu Progres Pertumbuhan di Beranda diganti Informasi Cuaca**
  (Open-Meteo, gratis tanpa API key): suhu & kondisi sekarang, rentang suhu
  hari ini, kelembapan, angin, peluang hujan — plus **saran kegiatan tani**
  sesuai cuaca (mis. peluang hujan besar → tunda pemupukan). Kota bisa diganti
  (pencarian kota/kabupaten), ada tombol segarkan, dan data terakhir
  tersimpan sebagai cache saat offline. Default: Jakarta.
- **Kartu Perhatian diganti Kegiatan Hari Ini** (kotak notifikasi di Beranda):
  daftar kegiatan yang harus dilakukan — pupuk HARI INI (dengan dosisnya),
  pupuk besok (siapkan), panen hari ini / ≤3 hari, lewat masa panen, dan
  catatan pertumbuhan yang tertunda ≥7 hari, masing-masing dengan ikonnya.

## v1.10.0

- **Tombol Tes Notifikasi** di Pengaturan → Pengingat Pupuk: mengirim
  notifikasi contoh saat itu juga ("Waktunya pupuk: Contoh — Petak 1…") supaya
  bisa memastikan izin & tampilannya beres tanpa menunggu jadwal beneran.
  Bila izin belum diberikan, tombol ini meminta izin dulu.

## v1.9.0

- **Jam pengingat sekarang bisa custom bebas** — selain 8 chip preset, ada
  tombol **Atur Jam Sendiri** yang membuka pemilih jam (time picker 24 jam):
  jam & menit berapa pun bisa dipilih (mis. 06.45 atau 19.30). Berlaku untuk
  pengingat hari-H dan H-1.

## v1.8.0

- **Pengingat pupuk sekarang bisa diatur lengkap** (Pengaturan → Pengingat
  Pupuk): **jam pengingat bisa dipilih** (05.00 / 05.30 / 06.00 / 06.30 /
  07.00 / 08.00 / 16.00 / 17.00, default 07.00) dan ada saklar **Pengingat
  H-1** — notifikasi tambahan sehari sebelumnya di jam yang sama ("Besok
  waktunya pupuk… siapkan dari sekarang"). Alarm hari-H & H-1 dijadwalkan
  ulang otomatis setiap setelan berubah. Kartu status di menu Jadwal Pupuk
  menampilkan setelan yang sedang aktif.

## v1.7.0

- **Menu Utama dipangkas jadi 6 fokus**: Jenis Tanaman, Dosis Pupuk, Jadwal
  Pupuk, Kalkulator Dosis, Diagnosa Gejala, Pengaturan. (Fitur lain tetap ada
  lewat tab bawah: Pantau untuk umur/catat tumbuh, dsb.)
- **Menu Jadwal Pupuk sekarang layar khusus**: timeline semua aplikasi pupuk
  per petak lengkap dengan tanggal kalender & status (sudah lewat / HARI INI /
  n hari lagi).
- **Notifikasi pengingat pupuk**: alarm jam 07.00 pagi di hari pemupukan
  (judul petak + pupuk & dosisnya), dijadwalkan ulang otomatis setiap aplikasi
  dibuka, setiap data tanaman berubah, dan setelah HP menyala ulang (boot
  receiver). Saklar on/off + permintaan izin notifikasi ada di Pengaturan.

## v1.6.0

- **Foto tanaman kustom bisa diatur sendiri** — di form Tambah Tanaman Baru,
  bagian Foto/Ikon sekarang punya 3 pilihan: (1) foto bawaan (8 foto tanaman),
  (2) **foto dari galeri HP sendiri** (dipangkas persegi 512px & disimpan di
  penyimpanan internal aplikasi), (3) ikon garis seperti sebelumnya.
  Foto galeri ikut terhapus otomatis bila tanaman kustomnya dihapus.

## v1.5.0

- **Ikon tanaman diganti FOTO tanaman asli** — foto jauh lebih gampang dikenali
  (dan lebih edukatif) daripada ikon garis. 8 foto tanaman bawaan dari
  Wikimedia Commons / Flickr berlisensi bebas (CC BY / CC BY-SA), dipotong
  persegi 512px (total ±517 KB, tetap ringan & offline). Ikon vektor IconOven
  tetap dipakai untuk tanaman kustom & cadangan.
- Kredit foto: Padi — kontributor Wikimedia Commons (CC BY-SA 4.0);
  Jagung — theilr (CC BY-SA); Kedelai — United Soybean Board (CC BY);
  Cabai Merah — Johnnybam (CC BY-SA 4.0); Cabai Rawit — Prathvi Acharya
  (CC BY-SA 4.0); Tomat — Steffen Bauer / saatpilot.de (CC BY 4.0);
  Bawang Merah — Evan-Amos (CC BY-SA 3.0); Mentimun — OakleyOriginals (CC BY).

## v1.4.0

- **Tambah Tanaman Baru** — di menu Jenis Tanaman sekarang ada tombol tambah:
  pengguna bisa membuat tanaman sendiri (nama, nama latin opsional, kategori,
  pilih ikon dari 8 ikon tanaman, umur panen HST, jarak tanam, populasi/ha,
  deskripsi). Fase pertumbuhan (4 fase) & jadwal pupuk umum (dasar + 2 susulan)
  dibuat otomatis mengikuti umur panennya. Tanaman kustom tersimpan lokal dan
  langsung bisa dipakai di Pantau, Kalkulator Dosis & Kalender Tanam; bisa
  dihapus lagi dari halaman detailnya.

## v1.3.1

- **Ikon tanaman diganti total** — ikon Font Awesome untuk tanaman memang tidak
  ada yang persis (mentimun tadinya wortel, tomat apel, bawang merah layer).
  Sekarang memakai set ikon **IconOven (lisensi MIT)** yang digambar sesuai
  tanamannya: padi = malai gandum, jagung = tongkol berkulit, kedelai = polong
  berbiji, cabai merah = cabai, cabai rawit = cabai + api (lebih pedas),
  tomat = tomat berkelopak, bawang merah = umbi berakar, mentimun = mentimun
  + irisannya. Dibundel sebagai vector drawable, tetap offline & mengikuti warna tema.
  Ikon UI lain tetap Font Awesome.

## v1.3.0 — monitoring makin lengkap, multifungsi

Pilihan fitur dari sisi pengembang, sesuai tujuan aplikasi (monitoring + multifungsi):

- **Perhatian Hari Ini** (Beranda) — peringatan otomatis dari data monitoring:
  pupuk jatuh tempo ≤3 hari, panen ≤7 hari, lewat masa panen, dan tanaman yang
  ≥7 hari belum dicatat pertumbuhannya.
- **Grafik Pertumbuhan** (Pantau) — grafik garis tinggi tanaman dari log +
  statistik kenaikan cm & rata-rata cm/hari.
- **Diagnosa Gejala** — 9 gejala umum (daun kuning, bercak, layu, keriting,
  bunga rontok, busuk ujung buah, dll) dengan kemungkinan penyebab & tindakan.
- **Kalender Tanam** — tanaman yang cocok ditanam per bulan + musimnya.
- **Usaha Tani** — catat biaya & hasil panen per petak, laba/rugi otomatis,
  dan **Bagikan Rekap** ke aplikasi lain (mis. WhatsApp).

## v1.2.0

- Semua emoji diganti ikon **Font Awesome Free Solid 6.5.2** (font dibundel
  lokal di `assets/fonts/`, offline) — komponen `FaIcon`, kode glif diverifikasi dari cmap font.
- Tampilan **minimalis**: header biru rata tanpa gradasi, kartu putih bergaris
  tipis tanpa bayangan, sudut 14dp, chip putih bergaris (biru saat aktif).
- Tab Info menjadi **Pengaturan**: profil nama, **Periksa Pembaruan** (cek rilis
  terbaru dari GitHub Releases repo ini; bila ada versi baru tampil catatan
  rilis + tombol Unduh APK / Halaman Rilis), Cara Pakai & Tentang Dosis.

## Teknis

- Package: `id.autodosingagro` • Kotlin + Jetpack Compose (Material 3)
- Build hanya via GitHub Actions; keystore tetap (JKS) di-pin sejak rilis
  pertama lewat secret `AUTODOSING_*`, fingerprint diverifikasi `apksigner`
  di CI sebelum APK diterbitkan.

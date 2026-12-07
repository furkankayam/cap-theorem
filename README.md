# Ticket Lab: CAP teoremini bir bilet gişesiyle göster

1 ana bayi + 4 alt bayi. Hepsi aynı Spring Boot imajından çalışıyor. Mod (CP/AP) çalışırken değiştirilebiliyor.

## Çalıştır
```bash
docker compose up --build            # başlangıç modu CP
MODE=AP docker compose up --build    # AP ile başlat
```

| Ekran | Adres |
|---|---|
| Ana bayi paneli (mod, partition, çakışmalar) | http://localhost:8080 |
| İzleme ekranı (5 node yan yana) | http://localhost:8080/monitor.html |
| Alt bayi gişeleri | http://localhost:8081 … 8084 |

## Akış

```
            ┌──────────── ANA BAYİ (main) ────────────┐
            │  MainLedger: resmi defter, synchronized │
            │  "ana bayiye ilk ulaşan satış kazanır"  │
            └───▲──────────────▲──────────────▲───────┘
  POST /internal/sell   GET /internal/snapshot (1 sn)  │
                │              │              │
          dealer1        dealer2  ...     dealer4
          (DealerReplica = son snapshot + offline outbox)
```

**Bağlantı varken** (iki modda da) alt bayi her satışı ana bayiye sorar ve sonucu hemen alır: OK ya da TAKEN.

**Bağlantı kopunca:**

| | CP | AP |
|---|---|---|
| Alt bayide satış | **UNAVAILABLE**, reddedilir | **ACCEPTED_OFFLINE**, outbox'a yazılır |
| Ekran | Kırmızı banner: "SATIŞ KAPALI" | Sarı banner: "OFFLINE SATIŞ" |
| Bağlantı gelince | Bir şey olmaz | Outbox ana bayiye gönderilir. Koltuk başkasına gitmişse **CONFLICT** oluşur, müşteriye iade gerekir |
| Bedel | Erişilebilirlik | Tutarlılık |

Mod sadece ana bayide değişir. Alt bayiler yeni modu bir sonraki senkronda öğrenir, yani partition altındaki bir bayi eski modda kalır.

## Partition yaratmanın 3 yolu
1. **Uygulama içi**: Ana bayi panelinde ya da izleme ekranında "Bağlantıyı kes" butonu. Alternatif: `./scripts/lab.sh cut dealer2`
2. **Gerçek ağ kopması**: `./scripts/lab.sh docker-cut dealer2`. Container `ticket-backbone` ağından koparılır. Ekranlar `ticket-edge` ağı üzerinden açık kalmaya devam eder.
   (Docker sürümüne göre port yayını da etkilenebilir. Öyle olursa 1. yöntemi kullan.)
3. **Çöküş ve donma**: `crash` / `revive` (docker stop/start), `freeze` / `thaw` (docker pause/unpause)

## Hazır senaryolar
```bash
./scripts/lab.sh scenario-cp            # partition: red, çift satış yok
./scripts/lab.sh scenario-ap            # partition: offline satış ve sonra ÇAKIŞMA
./scripts/lab.sh scenario-main-down AP  # ana bayi donar, bayiler botla satmaya devam eder
./scripts/lab.sh help
```

### Görsel demo (önerilen)
1. İzleme ekranını aç ve modu **AP** yap.
2. dealer2 ve dealer3 için **Kes** butonuna bas.
3. **Botlar ▶** butonuna bas. Kopuk bayiler offline satarken izleme ekranında sarı (farklı görünen) ve kırmızı (çift satılan) koltuklar belirir.
4. Kesilen bağlantıları **Bağla** butonuyla geri aç. Çakışma sayacı artar, iade listeleri dolar.
5. **Sıfırla** ile başa dön, modu **CP** yap ve aynı adımları tekrarla. Kopuk bayiler satış yapamaz, ama kırmızı koltuk hiç oluşmaz.

## Kod haritası
```
ticket-node/src/main/java/com/caplab/ticket/
  core/SaleService     CAP kararının verildiği yer (CP: reddet, AP: kuyruğa al)
  core/MainLedger      ana bayinin defteri ve çakışma tespiti
  core/DealerReplica   alt bayinin yerel görünümü (snapshot + outbox)
  core/SyncJob         alt bayide her saniye: outbox flush + snapshot çek
  core/BotJob          otomatik müşteri
  web/PartitionFilter  ana bayide: kesilmiş bayinin trafiğini düşürür
  web/*Controller      /api (ekranlar), /admin (yönetim), /internal (node'lar arası)
src/main/resources/static/   main.html, dealer.html, monitor.html (vanilla JS)
```

## Bilinçli basitleştirmeler ve sonraki adımlar
- Ana bayi tek bir lider ve onun yerine geçen kimse yok. CP modunda ana bayi düşerse herkes durur. Sonraki adım: Raft ile lider seçimi.
- Bağlantı varken alt bayi görünümü 1 saniyeye kadar geride kalabilir. İzleme ekranında kısa süreli sarı yanıp sönmeler bu yüzden normal.
- Çakışmada "ilk ulaşan kazanır" kuralı uygulanıyor. Alternatifler: vector clock, CRDT ya da iş kuralı (örneğin VIP müşteri önceliği).

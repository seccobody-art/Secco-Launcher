# Capture klasör yapısı

Her koşu için bir klasör açılır. `prepare_capture.py` bu klasörü ve `run.json` dosyasını otomatik oluşturur.

```
captures/
  suite-off_stationary_rec-off_r1/
    run.json                    # koşu bilgileri (prepare_capture.py üretir)
    capture_notes.txt           # kısa hatırlatma
    benchmark/
      report-YYYYMMDD-HHMMSS-SSS.json
    latest.log
    config.properties
    device-info.txt             # model, Android sürümü, SDK, SoC, GPU, RAM
    battery.txt                 # pil yüzdesi ve sıcaklığı
    thermal.txt                 # termal durum
    art-gc.log                  # ART GC pause satırları
    meminfo.txt
    logcat-crash.txt            # crash buffer
    logcat-telemetry.txt        # FATAL/ANR/am_kill/lmkd satırları
    crash-reports/              # varsa crash raporları
```

## Koşu klasörü açma

```bash
python3 prepare_capture.py --condition suite-off --scenario stationary --recording off --repeat 1 \
  --launcher "PojavLauncher" --launcher-version "<sürüm>" --renderer "<renderer>" \
  --jre "<java sürümü>" \
  --settings-fingerprint "RD6-SD6-Fancy-CloudsOff-ParticlesAll-VSyncOn-720p30"
```

Sonra:
1. Oyunun `benchmark/report-*.json`, `latest.log` ve `config.properties` dosyalarını klasöre kopyala.
2. `adb` bağlıysa `./collect_device_telemetry.sh captures/<run_id> <cihazdaki_instance_yolu> [paket_adi]` çalıştır. Cihaz bilgisi, pil, termal, GC, meminfo ve logcat bu adımda doldurulur.
3. `python3 export_stage26.py --capture captures/<run_id> --csv results/STAGE26_RAW_RESULTS.csv` ile satırı ekle.

Eksik pil/termal/GC/logcat dosyaları satırda `telemetry_complete=NO` ve not olarak işaretlenir. Crash/ANR/am_kill kanıtı varsa satır `INVALID` olur ve analizde dışlanır.
`_TEMPLATE/run.json` yalnız örnek alan yapısıdır; gerçek koşu değildir.

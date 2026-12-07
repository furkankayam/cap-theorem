#!/usr/bin/env bash
# CAP Lab komut aracı. Kullanım: ./scripts/lab.sh <komut> [argümanlar]
set -euo pipefail

MAIN=${MAIN:-http://localhost:8080}
declare -A PORT=([main]=8080 [dealer1]=8081 [dealer2]=8082 [dealer3]=8083 [dealer4]=8084)
NET=ticket-backbone

url()  { echo "http://localhost:${PORT[$1]:?bilinmeyen node: $1}"; }
j()    { curl -s -H 'Content-Type: application/json' "$@"; echo; }
say()  { printf '\n\033[1;36m▶ %s\033[0m\n' "$*"; }
wait_s() { printf '  … %ss bekleniyor\n' "$1"; sleep "$1"; }

cmd_mode()   { j -X POST "$MAIN/admin/mode" -d "{\"mode\":\"${1:?CP|AP}\"}"; }
cmd_reset()  { j -X POST "$MAIN/admin/reset"; }
cmd_cut()    { j -X POST   "$MAIN/admin/partition/${1:?dealerX}"; }
cmd_heal()   { j -X DELETE "$MAIN/admin/partition/${1:?dealerX}"; }
cmd_sell()   { j -X POST "$(url "${1:?node}")/api/sell" -d "{\"seatId\":\"${2:?koltuk}\",\"buyer\":\"${3:-Musteri}\"}"; }
cmd_bot()    { j -X POST "$(url "${1:?node}")/api/bot" -d "{\"enabled\":${2:-true}}"; }
cmd_bots()   { for d in dealer1 dealer2 dealer3 dealer4; do cmd_bot "$d" "${1:-true}" >/dev/null || true; done; echo "botlar: ${1:-true}"; }
cmd_state()  { curl -s "$(url "${1:-main}")/api/state" | python3 -c '
import json, sys
s = json.load(sys.stdin)
sold = [x for x in s["seats"] if x["status"] != "FREE"]
print("%s  mode=%s  dolu=%d  metrics=%s" % (s["nodeId"], s["mode"], len(sold), s["metrics"]))
if "mainReachable" in s:
    print("  ana bayi erişilebilir=%s  kuyruk=%d" % (s["mainReachable"], len(s["pending"])))
print("  çakışma=%d" % len(s["conflicts"]))' || echo "${1:-main}: erişilemiyor"; }

# ---- Docker seviyesinde arızalar ----
cmd_docker-cut()  { docker network disconnect "$NET" "${1:?node}" && echo "$1 backbone ağından koparıldı"; }
cmd_docker-heal() { docker network connect --alias "${1}-bb" "$NET" "${1:?node}" && echo "$1 backbone ağına bağlandı"; }
cmd_crash()   { docker stop "${1:?node}"; }
cmd_revive()  { docker start "${1:?node}"; }
cmd_freeze()  { docker pause "${1:?node}"; }
cmd_thaw()    { docker unpause "${1:?node}"; }

# ---- Hazır senaryolar ----
cmd_scenario-cp() {
  say "CP senaryosu: partition'da azınlık REDDEDER"
  cmd_reset >/dev/null; cmd_mode CP >/dev/null; wait_s 2
  say "dealer2'yi ana bayiden kopar";            cmd_cut dealer2
  say "dealer2 A1 satmaya çalışıyor (beklenen: UNAVAILABLE)"; cmd_sell dealer2 A1 Ayse
  say "dealer1 A1 satıyor (beklenen: OK)";        cmd_sell dealer1 A1 Mehmet
  say "Bağlantıyı geri getir";                    cmd_heal dealer2; wait_s 2
  cmd_state main; cmd_state dealer2
  say "Sonuç: çift satış yok, ama partition boyunca dealer2 hiç satış yapamadı."
}

cmd_scenario-ap() {
  say "AP senaryosu: partition'da herkes satar, sonra ÇAKIŞMA"
  cmd_reset >/dev/null; cmd_mode AP >/dev/null; wait_s 2
  say "dealer2'yi ana bayiden kopar";            cmd_cut dealer2
  say "dealer2 A1 satıyor (beklenen: ACCEPTED_OFFLINE)"; cmd_sell dealer2 A1 Ayse
  say "dealer1 aynı A1'i satıyor (beklenen: OK)"; cmd_sell dealer1 A1 Mehmet
  say "İzleme ekranında A1 şimdi KIRMIZI yanıp sönmeli"; wait_s 4
  say "Bağlantıyı geri getir";                    cmd_heal dealer2; wait_s 3
  cmd_state main; cmd_state dealer2
  say "Sonuç: dealer2 hep hizmet verdi, ama Ayse'nin bileti iade listesine düştü."
}

cmd_scenario-main-down() {
  local mode=${1:-CP}
  say "Ana bayi donuyor ($mode modunda)"
  cmd_reset >/dev/null; cmd_mode "$mode" >/dev/null; wait_s 2
  cmd_bots true; wait_s 3
  say "docker pause main";                         cmd_freeze main; wait_s 8
  for d in dealer1 dealer2 dealer3 dealer4; do cmd_state "$d"; done
  say "docker unpause main";                       cmd_thaw main; wait_s 4
  cmd_bots false; cmd_state main
}

usage() {
  cat <<'EOF'
Kullanım: ./scripts/lab.sh <komut>

  Uygulama içi:
    mode CP|AP                 Modu ayarla
    reset                      Etkinliği sıfırla
    cut dealerX / heal dealerX Ana bayi <-> alt bayi partition
    sell <node> <koltuk> [ad]  Satış yap  (ör: sell dealer2 A1 Ayse)
    bot <node> true|false      Tek node'da bot
    bots true|false            Tüm alt bayilerde bot
    state [node]               Özet durum

  Docker seviyesinde:
    docker-cut <node>          Container'ı backbone ağından kopar (gerçek partition)
    docker-heal <node>         Geri bağla
    crash <node> / revive <node>   docker stop / start
    freeze <node> / thaw <node>    docker pause / unpause

  Senaryolar:
    scenario-cp                Partition'da CP: red, çift satış yok
    scenario-ap                Partition'da AP: offline satış + çakışma
    scenario-main-down [CP|AP] Ana bayi donunca bayiler ne yapıyor
EOF
}

c=${1:-help}; shift || true
if declare -F "cmd_$c" >/dev/null; then "cmd_$c" "$@"; else usage; fi

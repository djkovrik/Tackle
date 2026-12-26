# Два частных сервера Mastodon для Tackle на Windows

На одном ПК можно запустить два независимых экземпляра Mastodon, открыть их с физического Android через обычный HTTPS и проверить федерацию без собственного домена и публичных входящих портов. Для проверок на одном сервере достаточно выполнить шаги 1–5 для первой ВМ. Для федерации повторите их для второй и настройте шаг 6 с обеих сторон.

Проверенная конфигурация — Windows 11, PowerShell 7, VirtualBox, две Ubuntu 24.04 LTS amd64, Docker Compose v2, Mastodon 5.0.4, PostgreSQL 14, Redis 7, Nginx, Tailscale и Edge. Приложение Android использует обычную сборку без relay. Внешняя почта, Elasticsearch и доставка через FCM в эту схему не входят. Версии отражают тестовый стенд. Перед сменой версии сверяйте [параметры Mastodon](https://docs.joinmastodon.org/admin/config/) и требования её образов.

## Если стенд уже создан

В PowerShell 7 запустите локальные скрипты из папок ВМ. Они находятся вне репозитория. Разделы установки предназначены только для новых узлов.

```powershell
& D:\Sources\VM\Tackle-Mastodon\Start-Lab.ps1
& D:\Sources\VM\Tackle-Peer\Start-Peer.ps1
```

Каждый скрипт запускает свою ВМ при необходимости, поднимает локальный SSH-туннель, проверяет домен через HTTPS и открывает отдельный профиль Edge. На Android включите Tailscale и введите полное имя нужной ВМ без схемы. Для диагностики перейдите к шагу 7.

| Параметр | Первый сервер | Второй сервер |
|---|---|---|
| ВМ и рабочая папка | `Tackle-Mastodon`, `D:\Sources\VM\Tackle-Mastodon` | `Tackle-Peer`, `D:\Sources\VM\Tackle-Peer` |
| Имя узла Tailscale | `tackle-lab` | `tackle-peer` |
| SSH на 127.0.0.1 | 22272 | 22273 |
| HTTPS-туннель на 127.0.0.1 | 58443 | 58444 |
| Профиль Edge | `Tackle-Lab-Edge` | `Tackle-Peer-Edge` |
| Ресурсы каждой ВМ | 1 vCPU, 4 ГБ RAM, динамический VDI до 32 ГБ | такие же |

В `D:\Sources\VM` хранятся две самостоятельные рабочие папки вне Git. В каждой папке лежат скрипты, SSH-ключи, `system.vdi`, `seed.iso` и `boot.log`. Файл настроек VirtualBox находится уровнем ниже, например `D:\Sources\VM\Tackle-Peer\Tackle-Peer\Tackle-Peer.vbox`. Исходный VMDK Ubuntu нужен для развёртывания. Работающий сервер использует VDI.

### Если снова потребуется перенести стенд

1. Штатно выключите обе ВМ и дождитесь `poweroff`. Сохраните UUID машин и носителей, контрольные суммы дисков и копии файлов `.vbox`.
2. Перед перемещением снимите нужную ВМ с регистрации через `VBoxManage unregistervm <имя>` без `--delete`. Проверьте `VBoxManage list dvds` и `VBoxManage list hdds`. Если в реестре остался прежний путь к уже отсоединённому `seed.iso`, повторная регистрация может завершиться с `E_INVALIDARG` из-за совпадения UUID. Сверьте UUID и убедитесь, что образ не используется другими ВМ. Уберите только старую запись через `VBoxManage closemedium dvd <UUID>` без удаления файла.
3. Перенесите рабочую папку целиком, включая файлы вне вложенного каталога VirtualBox. В конфигурации снятой с регистрации ВМ обновите абсолютные пути `system.vdi`, `seed.iso` и `boot.log`. Сохраните UUID. Зарегистрируйте ВМ через `VBoxManage registervm <полный-путь-к-файлу.vbox>`.
4. Сверьте UUID, контрольные суммы, пути и проброс SSH. Для проверки запуск не требуется.

```powershell
$v = "$env:ProgramFiles\Oracle\VirtualBox\VBoxManage.exe"
foreach ($vm in 'Tackle-Mastodon', 'Tackle-Peer') {
    & $v showvminfo $vm --machinereadable |
        Select-String '^(VMState=|CfgFile=|UUID=|uartmode1=|Forwarding|"SATA-[01]-0"=)'
    & $v showmediuminfo disk "D:\Sources\VM\$vm\system.vdi"
}
```

## Как проходит запрос

```text
Pixel → Tailscale → Serve:443 → Nginx 127.0.0.1:8080 → web:3000 или streaming:4000
Edge  → локальный SSH-туннель → Serve:443 → тот же Nginx

web / sidekiq на A → peerlink:443 → Unix-сокет в A → systemd-socket-proxyd
                   → Tailscale IPv4 узла B:443 → Serve на B → Nginx → web
```

Обе ВМ используют NAT и собственную изолированную сеть Docker с одинаковой подсетью. В каждой сети адрес `172.29.84.12` принадлежит локальному посреднику. Он передаёт байты TLS в один фиксированный пункт назначения. Клиент сохраняет имя соседнего сервера и проверяет его сертификат. Windows-туннель нужен только браузеру при конфликте маршрутов с VPN. Межсерверная доставка от него не зависит.

## 1. Подготовить пустую ВМ

Установите VirtualBox, OpenSSH Client, PowerShell 7.4+ и Python 3.10+. Выберите узел в первой строке. Для второго запуска откройте новый PowerShell и задайте `$peer = $true`. Сохраняйте переменные до конца установки. Не клонируйте уже авторизованную ВМ с её ключами, базой и идентичностью Tailscale.

```powershell
$peer = $false
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$v = "$env:ProgramFiles\Oracle\VirtualBox\VBoxManage.exe"
$vm = if ($peer) { 'Tackle-Peer' } else { 'Tackle-Mastodon' }
$node = if ($peer) { 'tackle-peer' } else { 'tackle-lab' }
$port = if ($peer) { 22273 } else { 22272 }
$local = if ($peer) { 58444 } else { 58443 }
$edgeProfile = if ($peer) { 'Tackle-Peer-Edge' } else { 'Tackle-Lab-Edge' }
$d = "D:\Sources\VM\$vm"
if (Test-Path -LiteralPath $d) { throw 'Нужна новая папка ВМ' }
New-Item -ItemType Directory -Path $d | Out-Null
Set-Location $d
$base = 'https://cloud-images.ubuntu.com/noble/current'
$image = 'noble-server-cloudimg-amd64.vmdk'
curl.exe -fSL "$base/SHA256SUMS" -o SHA256SUMS
curl.exe -fSL "$base/$image" -o $image
$line = @(Get-Content SHA256SUMS | Where-Object { ($_ -split '\s+')[-1].TrimStart('*') -eq $image })
if ($line.Count -ne 1 -or (Get-FileHash $image).Hash -ne $line[0].Substring(0,64)) {
    throw 'Проверьте образ Ubuntu'
}
ssh-keygen -q -t ed25519 -N '' -C $node -f vm_key
python -m pip install --target tools pycdlib==1.23.0
```

Каталог [Ubuntu Cloud Images](https://cloud-images.ubuntu.com/noble/current/) обновляется. Для одинаковых ВМ сохраните проверенную пару VMDK и SHA256SUMS и возьмите отдельную копию в каждой папке. Это также помогает при конфликте UUID исходного VMDK в реестре VirtualBox. Ограничьте доступ к рабочей папке своим профилем. Локальный ключ без парольной фразы даёт административный доступ в гостевую ОС.

Сохраните в текущей папке `seed.py`. Он собирает NoCloud ISO с публичным ключом, уникальным именем узла и установкой пакетов при первом запуске.

```python
import pathlib
import sys

sys.path.insert(0, "tools")
import pycdlib

P = pathlib.Path
node = sys.argv[1]
assert node in ("tackle-lab", "tackle-peer")
P("meta-data").write_text(f"instance-id: {node}-001\nlocal-hostname: {node}\n", encoding="utf-8", newline="\n")
P("user-data").write_text(f"""#cloud-config
users:
  - name: lab
    shell: /bin/bash
    sudo: ALL=(ALL) NOPASSWD:ALL
    lock_passwd: true
    ssh_authorized_keys:
      - {P('vm_key.pub').read_text().strip()}
ssh_pwauth: false
disable_root: true
runcmd:
  - apt-get update > /var/log/lab-apt.log 2>&1
  - DEBIAN_FRONTEND=noninteractive apt-get install -y docker.io docker-compose-v2 nginx >> /var/log/lab-apt.log 2>&1
""", encoding="utf-8", newline="\n")
iso = pycdlib.PyCdlib()
iso.new(interchange_level=3, rock_ridge="1.09", vol_ident="cidata")
for f in ["meta-data", "user-data"]:
    iso.add_file(f, "/" + f.upper().replace("-", "_") + ".;1", rr_name=f)
iso.write("seed.iso")
iso.close()
```

Создайте диск и ВМ. SSH слушает только loopback Windows.

```powershell
python seed.py $node
& $v createvm --name $vm --ostype Ubuntu_64 --basefolder $d --register
& $v modifyvm $vm --memory 4096 --cpus 1 --paravirtprovider kvm --nic1 nat `
    --natpf1 "ssh,tcp,127.0.0.1,$port,,22" --boot1 disk --boot2 none --boot3 none --boot4 none `
    --uart1 0x3F8 4 --uartmode1 file "$d\boot.log"
& $v clonemedium disk "$d\$image" "$d\system.vdi" --format VDI
& $v modifymedium disk "$d\system.vdi" --resize 32768
& $v storagectl $vm --name SATA --add sata --controller IntelAhci --portcount 2
& $v storageattach $vm --storagectl SATA --port 0 --device 0 --type hdd --medium "$d\system.vdi"
& $v storageattach $vm --storagectl SATA --port 1 --device 0 --type dvddrive --medium "$d\seed.iso"
& $v startvm $vm --type headless
```

После загрузки проверьте отпечаток ключа хоста по консоли ВМ или `boot.log`. В первый раз подтвердите совпадающий отпечаток. При последующих входах добавляйте `-o StrictHostKeyChecking=yes`.

```powershell
ssh -i vm_key -o UserKnownHostsFile=known_hosts -p $port lab@127.0.0.1
```

## 2. Подключить Tailscale и получить имя сайта

Войдите в одну тестовую сеть Tailscale на Windows, телефоне и обеих ВМ. Ограничьте доступ к узлам доверенными устройствами и разрешите TCP 443 между узлами в обе стороны. В консоли DNS включите MagicDNS и HTTPS Certificates. Выбирайте нейтральные имена, поскольку имена сертификатов видны в публичном журнале. См. [HTTPS в Tailscale](https://tailscale.com/docs/how-to/set-up-https-certificates) и [Serve](https://tailscale.com/docs/features/tailscale-serve). Для этого стенда используется только Serve. Funnel не включайте.

На Android можно установить Tailscale из Google Play либо взять официальный APK из [стабильных сборок](https://pkgs.tailscale.com/stable/), проверить опубликованную контрольную сумму и подпись, затем установить через ADB на выбранный телефон. Подтвердите VPN на телефоне. Если Android уже использует другой VPN, переключение может прервать его работу.

Далее команды Bash выполняются **внутри каждой новой ВМ**. Дождитесь окончания cloud-init, иначе apt может быть занят. Сначала убедитесь, что пакеты установлены.

```bash
sudo cloud-init status --wait
sudo docker compose version
sudo -i
set -e
curl -fsSL https://pkgs.tailscale.com/stable/ubuntu/noble.noarmor.gpg -o /usr/share/keyrings/tailscale-archive-keyring.gpg
curl -fsSL https://pkgs.tailscale.com/stable/ubuntu/noble.tailscale-keyring.list -o /etc/apt/sources.list.d/tailscale.list
chmod 644 /usr/share/keyrings/tailscale-archive-keyring.gpg /etc/apt/sources.list.d/tailscale.list
apt-get update
apt-get install -y tailscale
systemctl enable --now tailscaled docker nginx
tailscale up --hostname="$(hostname -s)" --accept-dns=false
tailscale ip -4
tailscale status --json | python3 -c 'import sys,json; print(json.load(sys.stdin)["Self"]["DNSName"].rstrip("."))'
```

Пройдите вход по ссылке локально, не копируйте её в отчёт. Запишите полное DNS-имя и IPv4 каждой ВМ. Используйте фактические значения из вывода. После заведения пользователей сохраняйте `LOCAL_DOMAIN` и имя сети. Смена домена затрагивает идентичность аккаунтов.

## 3. Запустить Mastodon внутри ВМ

В том же Bash от root создайте новый проект. Команды ниже рассчитаны на пустой каталог. После установки храните `.env` и `.env.production` вместе с резервными копиями данных в закрытом хранилище. Не генерируйте ключи повторно для существующей базы. Не включайте вывод команд с подстановкой секретов.

```bash
set -e
test ! -e /opt/tackle
mkdir -m 700 /opt/tackle
cd /opt/tackle
umask 077
cat > compose.yaml <<'YAML'
name: tackle
x-app: &app
  image: ghcr.io/mastodon/mastodon:v5.0.4
  restart: unless-stopped
  env_file: .env.production
  depends_on:
    db: {condition: service_healthy}
    redis: {condition: service_healthy}
  volumes:
    - uploads:/opt/mastodon/public/system
services:
  db:
    image: postgres:14-alpine
    restart: unless-stopped
    environment:
      POSTGRES_DB: mastodon_production
      POSTGRES_USER: mastodon
      POSTGRES_PASSWORD: ${PG_PASSWORD:?}
    volumes:
      - data:/var/lib/postgresql/data
    shm_size: 256mb
    healthcheck:
      test: ["CMD", "pg_isready", "-U", "mastodon", "-d", "mastodon_production"]
      interval: 5s
      retries: 15
  redis:
    image: redis:7-alpine
    restart: unless-stopped
    volumes:
      - cache:/data
    healthcheck:
      test: ["CMD", "redis-cli", "ping"]
      interval: 5s
      retries: 15
  web:
    <<: *app
    command: bundle exec puma -C config/puma.rb
    networks:
      default:
        ipv4_address: 172.29.84.10
  sidekiq:
    <<: *app
    command: bundle exec sidekiq -c 3
  streaming:
    image: ghcr.io/mastodon/mastodon-streaming:v5.0.4
    restart: unless-stopped
    command: node ./streaming/index.js
    env_file: .env.production
    depends_on:
      - db
      - redis
    networks:
      default:
        ipv4_address: 172.29.84.11
networks:
  default:
    internal: true
    ipam:
      config:
        - subnet: 172.29.84.0/24
volumes:
  data:
  cache:
  uploads:
YAML
test -f .env || echo "PG_PASSWORD=$(openssl rand -hex 32)" >.env
touch .env.production
docker compose config -q
docker compose pull
docker compose up -d --wait db redis
docker compose run --rm --no-deps -T -u root web chown -R mastodon:mastodon /opt/mastodon/public/system
```

Для второй ВМ вместо повторного скачивания через `docker compose pull` можно перенести только базовые образы. Именно так создан второй узел. Выполните из PowerShell 7.4+ на Windows перед запуском БД второй ВМ. Более старые оболочки могут повредить бинарный поток при перенаправлении.

```powershell
Set-Location D:\Sources\VM\Tackle-Mastodon
ssh -T -o StrictHostKeyChecking=yes -o UserKnownHostsFile=known_hosts -i vm_key -p 22272 lab@127.0.0.1 `
    'sudo docker save ghcr.io/mastodon/mastodon:v5.0.4 ghcr.io/mastodon/mastodon-streaming:v5.0.4 postgres:14-alpine redis:7-alpine' > D:\Sources\VM\Tackle-Peer\containers.tar
Set-Location D:\Sources\VM\Tackle-Peer
Get-FileHash containers.tar
scp -o StrictHostKeyChecking=yes -o UserKnownHostsFile=known_hosts -i vm_key -P 22273 containers.tar lab@127.0.0.1:/home/lab/
```

На втором узле сравните `sha256sum /home/lab/containers.tar` с результатом Get-FileHash. При совпадении выполните `docker load -i /home/lab/containers.tar`, затем продолжите с `docker compose up -d --wait db redis`. После успешного импорта временные архивы можно удалить.

Создайте независимые секреты на каждом узле. Если пришлось переподключиться, вернитесь в root Bash и в `/opt/tackle`. Проверка имени должна показать текущую ВМ. SMTP здесь указывает на неработающий локальный порт, поэтому подтверждение учётных записей выполняется через tootctl.

```bash
set -e
cd /opt/tackle
umask 077
name=$(tailscale status --json|python3 -c 'import json,sys;d=json.load(sys.stdin);assert d["BackendState"]=="Running";print(d["Self"]["DNSName"].rstrip("."))')
test -n "$name"
printf 'LOCAL_DOMAIN=%s\n' "$name"
test ! -s .env.production
. ./.env
cat > .env.production <<EOF
LOCAL_DOMAIN=$name
RAILS_ENV=production
NODE_ENV=production
RAILS_SERVE_STATIC_FILES=true
REDIS_HOST=redis
REDIS_PORT=6379
DB_HOST=db
DB_USER=mastodon
DB_NAME=mastodon_production
DB_PASS=$PG_PASSWORD
DB_PORT=5432
DB_SSLMODE=disable
ES_ENABLED=false
SECRET_KEY_BASE=$(openssl rand -hex 64)
ACTIVE_RECORD_ENCRYPTION_PRIMARY_KEY=$(openssl rand -hex 16)
ACTIVE_RECORD_ENCRYPTION_DETERMINISTIC_KEY=$(openssl rand -hex 16)
ACTIVE_RECORD_ENCRYPTION_KEY_DERIVATION_SALT=$(openssl rand -hex 16)
WEB_CONCURRENCY=0
MAX_THREADS=4
STREAMING_CLUSTER_NUM=1
DEFAULT_LOCALE=en
SMTP_SERVER=127.0.0.1
SMTP_PORT=1025
SMTP_FROM_ADDRESS=lab@$name
EOF
docker compose run --rm -T --no-deps web bin/rails mastodon:webpush:generate_vapid_key </dev/null >keygen.log 2>&1
grep -E '^VAPID_(PUBLIC|PRIVATE)_KEY=' keygen.log >>.env.production
test "$(grep -c '^VAPID_' .env.production)" = 2
docker compose run --rm -T web bin/rails db:prepare </dev/null >prepare.log 2>&1
docker compose up -d </dev/null >launch.log 2>&1
docker compose ps
```

Дайте Puma время запуститься. Если шаг остановился, проверьте логи в `/opt/tackle` локально. Файл `keygen.log` содержит приватный ключ. Не публикуйте его и не выводите развёрнутый Compose с секретами в отчёты. Команда `docker compose config -q` валидирует конфигурацию без её печати.

## 4. Настроить HTTPS и создать тестового пользователя

Замените дефолтный сайт Nginx только в выделенной ВМ. Контейнеры не публикуют порты Docker наружу. Serve завершает TLS и передаёт запрос на loopback, Nginx направляет WebSocket в streaming.

```bash
umask 022
cd /opt/tackle
cat >/etc/nginx/sites-available/tackle <<'NGINX'
map $http_upgrade $lab_connection {
  default upgrade;
  '' close;
}
server {
  listen 127.0.0.1:8080 default_server;
  server_name _;
  client_max_body_size 100m;
  access_log off;
  proxy_http_version 1.1;
  proxy_set_header Host $host;
  proxy_set_header X-Forwarded-Host $host;
  proxy_set_header X-Forwarded-Proto https;
  proxy_set_header X-Forwarded-For $remote_addr;
  proxy_set_header Upgrade $http_upgrade;
  proxy_set_header Connection $lab_connection;
  proxy_read_timeout 300s;
  location /api/v1/streaming {
    proxy_buffering off;
    proxy_pass http://172.29.84.11:4000;
  }
  location / {
    proxy_pass http://172.29.84.10:3000;
  }
}
NGINX
ln -sfn /etc/nginx/sites-available/tackle /etc/nginx/sites-enabled/tackle
if [ -L /etc/nginx/sites-enabled/default ];then unlink /etc/nginx/sites-enabled/default;fi
nginx -t; systemctl reload nginx
tailscale serve --bg --https=443 http://127.0.0.1:8080
tailscale serve status
name=$(sed -n 's/^LOCAL_DOMAIN=//p' .env.production)
curl -fsS --resolve "$name:443:$(tailscale ip -4)" "https://$name/api/v2/instance" |
  python3 -c 'import json,sys; d=json.load(sys.stdin); print(d["domain"], d["version"], d["registrations"]["enabled"])'
```

Проверьте своё имя, версию 5.0.4, закрытую регистрацию (`False`) и режим `tailnet only`. При первом соединении может потребоваться время для выдачи сертификата.

Создайте по обычному пользователю на каждом узле с разными именами. Используйте пример ниже только на новом сервере. Указанный почтовый домен не имеет рабочего MX. Исключение применяется к одной команде. Полученный пароль сохраните в локальном менеджере секретов. Не передавайте его в чат.

```bash
cd /opt/tackle
name=$(sed -n 's/^LOCAL_DOMAIN=//p' .env.production)
login=testone  # на второй ВМ задайте testtwo
docker compose exec -T -e EMAIL_DOMAIN_ALLOWLIST="$name" web bin/tootctl accounts create "$login" \
  --email="$login@$name" --confirmed --approve
```

## 5. Подключить Windows и Android

На телефоне откройте `https://<полное-имя-ВМ>/api/v2/instance` в браузере и убедитесь, что сертификат принимается. Затем войдите в Tackle по полному имени сервера. Если Windows напрямую открывает тот же адрес, достаточно отдельных профилей Edge.

На нашем ПК второй VPN перехватывал трафик Windows. Для каждого сайта помог отдельный SSH-туннель. Следующий фрагмент воспроизводит логику Start-Lab.ps1 и Start-Peer.ps1. Выполните в PowerShell с переменными из шага 1. Используйте незанятый локальный порт. На повторном запуске при живом туннеле пропустите создание нового. При первом подключении убедитесь, что оба SSH-ключа хостов уже проверены в соответствующих каталогах.

```powershell
Set-Location $d
$sshArgs = @('-o','BatchMode=yes','-o','StrictHostKeyChecking=yes','-o','UserKnownHostsFile=known_hosts','-i','vm_key','-p',"$port")
$ts = ssh @sshArgs lab@127.0.0.1 'tailscale status --json' | ConvertFrom-Json
if ($ts.BackendState -ne 'Running') { throw 'Проверьте Tailscale' }
$site = $ts.Self.DNSName.TrimEnd('.')
$addr = ssh @sshArgs lab@127.0.0.1 'tailscale ip -4'
$forward = "127.0.0.1:${local}:${addr}:443"
$tunnel = Start-Process ssh.exe -WindowStyle Hidden -WorkingDirectory $d -PassThru `
    -ArgumentList ($sshArgs + @('-N','-o','ExitOnForwardFailure=yes','-o','ServerAliveInterval=20','-L',$forward,'lab@127.0.0.1'))
Start-Sleep -Seconds 2
if ($tunnel.HasExited) { throw 'Не удалось открыть SSH-туннель' }
$instance = curl.exe -fsS --noproxy '*' --connect-to "${site}:443:127.0.0.1:${local}" "https://$site/api/v2/instance" | ConvertFrom-Json
if ($instance.domain -ne $site) { throw 'Домен не совпал' }
$edge = "${env:ProgramFiles(x86)}\Microsoft\Edge\Application\msedge.exe"
Start-Process $edge -ArgumentList @(
    "--user-data-dir=`"$env:LOCALAPPDATA\$edgeProfile`"", '--no-first-run', '--no-default-browser-check',
    "--host-resolver-rules=`"MAP $site 127.0.0.1:${local}`"", "https://$site/"
)
```

Адрес в браузере сохраняет имя сервера. Правило действует в этом экземпляре Edge. Если профиль уже открыт, закройте только его окна и переоткройте с нужными аргументами. Для входа в другой сервер используйте его профиль. Не отключайте проверку TLS.

## 6. Разрешить федерацию только с соседней ВМ

Выполните блок дважды, в каждой Ubuntu от root. На A укажите DNS-имя и Tailscale IPv4 **узла B**, на B — **узла A**. Не указывайте адрес хоста Windows или собственный адрес ВМ. Сначала проверьте, что соседний сайт отвечает. Используйте данные шага 2.

```bash
set -e
cd /opt/tackle
peer_name='<полное имя соседней ВМ без точки в конце>'
peer_ip='<Tailscale IPv4 соседней ВМ>'
[[ "$peer_name" =~ ^[a-z0-9.-]+\.ts\.net$ ]]
[[ "$peer_ip" =~ ^100\.[0-9]+\.[0-9]+\.[0-9]+$ ]]
test "$peer_ip" != "$(tailscale ip -4)"
curl -fsS --resolve "$peer_name:443:$peer_ip" "https://$peer_name/api/v2/instance" |
  python3 -c 'import json,sys; assert json.load(sys.stdin)["domain"] == sys.argv[1]' "$peer_name"
test -x /usr/lib/systemd/systemd-socket-proxyd
docker network inspect tackle_default --format '{{range .Containers}}{{.IPv4Address}} {{end}}'
```

Проверьте, что адрес `172.29.84.12` свободен. Смысл схемы в том, чтобы разрешить Mastodon ровно один частный адрес, с которого можно попасть только на HTTPS соседа. Не добавляйте всю подсеть Docker или Tailscale в `ALLOWED_PRIVATE_ADDRESSES`. И web, и фоновый обработчик sidekiq должны видеть одно и то же сопоставление имени. Для сокета используется UID 991, совпадающий с пользователем peerlink. JS запускается через Node из уже скачанного образа streaming. Отдельную службу streaming менять не нужно.

Продолжайте в том же Bash. Этот блок создаёт два юнита systemd и дополнительный файл Compose. Завершающие команды пересоздадут web и sidekiq, поэтому договоритесь о коротком перерыве, если уже идёт прогон.

```bash
umask 022
test ! -e compose.override.yaml
test ! -e /etc/systemd/system/tackle-link.socket
mkdir -m 755 /opt/tackle/link
cat >/etc/systemd/system/tackle-link.socket <<'EOF'
[Unit]
Description=Local socket for the other Tackle VM
[Socket]
ListenStream=/opt/tackle/link/peer.sock
SocketMode=0600
SocketUser=991
RemoveOnStop=yes
[Install]
WantedBy=sockets.target
EOF
cat >/etc/systemd/system/tackle-link.service <<EOF
[Unit]
Description=TLS passthrough to the other Tackle VM over Tailscale
After=tailscaled.service
[Service]
ExecStart=/usr/lib/systemd/systemd-socket-proxyd ${peer_ip}:443
DynamicUser=yes
PrivateTmp=yes
ProtectSystem=strict
ProtectHome=yes
NoNewPrivileges=yes
EOF
cat >link/bridge.cjs <<'EOF'
const net = require('node:net')
net.createServer(client => {
 const upstream = net.connect('/link/peer.sock')
 const stop = () => { client.destroy(); upstream.destroy() }
 for (const socket of [client, upstream]) {
   socket.on('error',stop).on('close',stop).setTimeout(120000,stop)
 }
 client.pipe(upstream).pipe(client)
}).listen(443, '0.0.0.0')
EOF
cat >compose.override.yaml <<EOF
x-federation: &fed
  extra_hosts:
    - "${peer_name}:172.29.84.12"
  environment:
    ALLOWED_PRIVATE_ADDRESSES: "172.29.84.12/32"
services:
  web: *fed
  sidekiq: *fed
  peerlink:
    image: ghcr.io/mastodon/mastodon-streaming:v5.0.4
    entrypoint: ["node", "/link/bridge.cjs"]
    restart: unless-stopped
    user: "991:991"
    read_only: true
    cap_drop: [ALL]
    security_opt: ["no-new-privileges:true"]
    sysctls:
      net.ipv4.ip_unprivileged_port_start: "443"
    volumes:
      - ./link:/link:ro
    networks:
      default:
        ipv4_address: 172.29.84.12
EOF
docker compose config -q
systemctl daemon-reload
systemctl enable --now tackle-link.socket
docker compose up -d --no-deps peerlink </dev/null
docker compose up -d --no-deps web sidekiq
docker compose ps
```

## 7. Проверить результат

На каждой ВМ в том же Bash после готовности обоих web выполните проверки из двух контейнеров. При новом входе заново задайте `peer_name` из шага 6. Проверка использует DNS-имя без подмены адреса в curl и проходит через весь канал peerlink.

```bash
cd /opt/tackle
systemctl is-active tackle-link.socket
docker network inspect tackle_default --format '{{.Internal}}'
for svc in web sidekiq; do
  docker compose exec -T "$svc" ruby -rnet/http -rjson -e '
    host = ARGV.fetch(0)
    h = Net::HTTP.new(host, 443)
    h.use_ssl = true
    h.open_timeout = 12
    h.read_timeout = 16
    reply = h.get("/api/v2/instance")
    reply.value
    data = JSON.parse(reply.body)
    abort "wrong domain" unless data["domain"] == host
    puts [reply.code, data["domain"], data["version"]].join(" ")
  ' "$peer_name"
done
```

Ожидаются `active`, `true` и HTTP 200 с доменом соседа в обоих контейнерах. Для проверки самой федерации нужны также события ActivityPub.

1. Найдите с A пользователя `@testtwo@<полное-имя-B>` и с B пользователя `@testone@<полное-имя-A>`. Проверьте домены в карточках.
2. Подпишитесь с A на B, при необходимости одобрите заявку. Дождитесь появления связи с обеих сторон.
3. На B создайте запись с уникальной меткой только для тестовых подписчиков. На A обновите Главную, проверьте автора, видимость и текст.
4. Измените текст на B и проверьте правку на A. Удалите запись на B, проверьте исчезновение на A. Отмените тестовую подписку и сверьте обе стороны.

При первоначальной настройке на Mastodon 5.0.4 эти события проверили через серверные службы и сверку состояния двух БД. Для E2E через Tackle и Web ведите отдельный протокол. Общая матрица — [Android и Mastodon Web](design/local-mastodon-e2e-prompt.md).

### Если что-то не работает

| Симптом | Что проверить |
|---|---|
| SSH ещё недоступен | Состояние ВМ, NAT на 127.0.0.1, порт конкретной ВМ, журнал boot.log. При смене ключа сначала проверьте новую ВМ в консоли. |
| apt сообщает о блокировке или NO_PUBKEY | Дождитесь cloud-init. Убедитесь, что ключ репозитория Tailscale и список источников доступны для чтения пользователю apt. |
| Serve отвечает 502 | Проверьте `nginx -t`, `docker compose ps`, запуск Puma и `curl -H "Host: $name" -H "X-Forwarded-Proto: https" http://127.0.0.1:8080/api/v2/instance`. |
| На телефоне сайт работает, на ПК нет | Проверьте SSH-туннель через curl с --connect-to, порт и профиль Edge. |
| Из Ubuntu сосед доступен, из контейнера нет | Проверьте `docker compose logs --tail=20 peerlink`, `systemctl status tackle-link.socket`, права на link/peer.sock и имя в extra_hosts. Убедитесь, что compose.override.yaml подхвачен. |
| Поиск работает, изменения не приходят | Проверьте путь из sidekiq в обе стороны, видимость, состояние подписки, очередь повторов и синхронизацию часов. Логи могут содержать приватные данные. |
| Изменился Tailscale IP | На противоположной ВМ поправьте адрес в tackle-link.service, выполните `systemctl daemon-reload` и `systemctl restart tackle-link.service`. Обновите соответствующий SSH-туннель на ПК. |

## 8. Остановка и отключение связи

Для обычной остановки закройте тестовые окна Edge. На готовом стенде выполните в PowerShell `& D:\Sources\VM\Tackle-Peer\Stop-Peer.ps1` и `& D:\Sources\VM\Tackle-Mastodon\Stop-Lab.ps1`. На новом стенде выполните `sudo shutdown -h now` в каждой ВМ и дождитесь штатного завершения. Для повторного запуска используйте `VBoxManage startvm` из шага 1 и подключение из шага 5. Сохраните диски, ключи и тома. Не выполняйте `docker compose down -v` для перезапуска.

Чтобы вернуться к двум изолированным сайтам, сначала уберите тестовые связи и дождитесь доставки удаления записей. Затем на обеих ВМ от root выполните блок ниже. Он рассчитан на compose.override.yaml, созданный только по шагу 6. Если в нём появились дополнительные настройки, сохраните их отдельно.

```bash
set -e
cd /opt/tackle
test -f compose.override.yaml
test ! -e compose.override.yaml.disabled
docker compose rm -sf peerlink
mv compose.override.yaml compose.override.yaml.disabled
docker compose up -d --no-deps web sidekiq
systemctl disable --now tackle-link.socket
systemctl stop tackle-link.service
docker compose ps
```

Ранее загруженные профили и события могут остаться в БД. Для возврата связи на каждой стороне восстановите имя compose.override.yaml, проверьте адрес соседа, включите сокет и выполните `docker compose up -d peerlink web sidekiq`. Повторите шаг 7.

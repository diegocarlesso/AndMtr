# AndMTR

Um clone do **WinMTR** para Android: mesmo fluxo de trabalho, mesmas colunas, mesmo relatório —
`ping` + `traceroute` combinados numa tabela que se atualiza continuamente, **sem root**.

<img src="docs/icon-512.png" width="96" alt="AndMTR">

## O que ele faz

| WinMTR (Windows) | AndMTR (Android) |
| --- | --- |
| Campo `Host:` com histórico e botão `Start`/`Stop` | idem |
| Tabela `Hostname / Nr / Loss % / Sent / Recv / Best / Avrg / Worst / Last` | idem (rola na horizontal) |
| Uma thread de ping por salto (TTL), atualizando em tempo real | idem, uma corrotina + um socket por salto |
| `Copy Text to clipboard` / `Copy HTML to clipboard` | `Copy Text` / `Copy HTML` |
| `Export TEXT` / `Export HTML` (gravam arquivo) | idem, via seletor de arquivos do Android (SAF) |
| `Options`: intervalo, tamanho do ping, resolver nomes | idem + timeout, máx. de saltos, tipo de sonda, versão de IP |
| Relatório em caixa ASCII | **byte a byte no mesmo formato**, pronto pra colar em chamado |

Extras que o WinMTR não tem, por conta das restrições do Android:

- **Tipo de sonda ICMP ou UDP.** ICMP echo é o que o WinMTR usa. UDP é o traceroute clássico e
  serve de plano B em aparelho/rede que bloqueia ICMP.
- **IPv4 / IPv6 / Auto.**
- Toque longo numa linha abre um menu com **Details…**, copiar host, copiar IP, copiar linha e
  traçar aquele salto.

## Detalhes de um salto

`Details…` abre uma janela com o que as bases públicas dizem sobre aquele endereço:

| Bloco | Fonte | O que traz |
| --- | --- | --- |
| Network | RDAP (`rdap.org` → RIR responsável) | detentor, faixa, CIDR, país, contato de abuse, datas |
| Autonomous system | RIPEstat | ASN de origem, nome do AS, prefixo anunciado |
| Routing registry | RIPEstat (IRR) | objetos `route` do **RADB** e dos registros dos RIRs |
| Location | ipwho.is | país, região, cidade, coordenadas, ISP |

RDAP é o que faz o caso brasileiro funcionar: a LACNIC não é coberta pelos espelhos de whois, mas
o `rdap.org` encaminha até o `rdap.registro.br` e traz o detentor certo. No rodapé há links para
**bgp.he.net, RADB, RIPEstat, RDAP e ipinfo**, para quando as respostas embutidas não bastarem.

Endereços privados (RFC 1918), CGNAT, loopback e afins não são consultados — a janela apenas nomeia
a faixa, porque registro nenhum sabe algo sobre elas.

Nada sai do aparelho até você abrir essa janela, e nada sai se você desmarcar **Look up IP details
online** em `Options`.

## Como funciona sem root

Um traceroute precisa ler os erros ICMP (`time exceeded`) que os roteadores devolvem, e um app
Android comum não pode abrir socket raw. A saída é a *error queue* do Linux:

1. O socket ICMP sem privilégio (`SOCK_DGRAM`/`IPPROTO_ICMP`, liberado pelo
   `net.ipv4.ping_group_range` que o Android deixa aberto) envia o echo com `IP_TTL` fixo.
2. Com `IP_RECVERR` ligado, o erro ICMP do roteador chega por `recvmsg(MSG_ERRQUEUE)`.
3. O endereço do roteador vem na mensagem de controle `SO_EE_OFFENDER`.

É exatamente o mecanismo do `traceroute` sem privilégio no Linux. O mesmo caminho existe no modo
UDP (aí o salto final se identifica pelo `port unreachable`). Tudo isso mora em
[`app/src/main/cpp/andmtr_core.c`](app/src/main/cpp/andmtr_core.c) — sem JNI, então dá pra compilar
e rodar o motor num Linux comum:

```bash
cc -O2 -o trace_cli tools/trace_cli.c app/src/main/cpp/andmtr_core.c -Iapp/src/main/cpp
sudo sysctl -w net.ipv4.ping_group_range="0 2147483647"   # só no PC; o Android já vem assim
./trace_cli 1.1.1.1 icmp 30
```

Se o aparelho recusar o socket ICMP, o app avisa e troca sozinho para UDP.

## Instalando

Requisitos: **Android 6.0 (API 23)** ou mais novo; arm64, arm32, x86 e x86_64.

### Com atualização automática (recomendado)

O [Obtainium](https://github.com/ImranR98/Obtainium) acompanha as releases deste repositório e
avisa/instala cada versão nova, sem loja e sem conta. Instale o Obtainium e toque no botão abaixo
já com o aparelho:

[![Adicionar ao Obtainium](https://img.shields.io/badge/Obtainium-adicionar%20AndMTR-1877F2?style=for-the-badge&logo=android&logoColor=white)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.diegocarlesso.andmtr%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fdiegocarlesso%2FAndMtr%22%2C%22author%22%3A%22diegocarlesso%22%2C%22name%22%3A%22AndMTR%22%2C%22additionalSettings%22%3A%22%7B%5C%22apkFilterRegEx%5C%22%3A%5C%22AndMTR-%5B0-9.%5D%2B%5C%5C%5C%5C.apk%5C%22%2C%5C%22invertAPKFilter%5C%22%3Afalse%2C%5C%22includePrereleases%5C%22%3Afalse%7D%22%7D)

Ou, no Obtainium: **Add App** → cole `https://github.com/diegocarlesso/AndMtr` → **Add**.

Todas as releases são assinadas com a mesma chave, então cada atualização instala por cima da
anterior, preservando suas preferências.

### Manual

Baixe o `AndMTR-<versão>.apk` em [Releases](https://github.com/diegocarlesso/AndMtr/releases),
copie para o aparelho e abra. O Android vai pedir permissão para instalar de fonte desconhecida —
é o normal para apps fora da Play Store. Os artefatos de cada build do GitHub Actions também
servem, se quiser uma versão ainda não publicada.

## Compilando

```bash
./gradlew assembleRelease     # app/build/outputs/apk/release/app-release.apk
./gradlew assembleDebug
./gradlew test                # testes de unidade + de tela (Robolectric)
```

Precisa apenas de JDK 17+ e do Android SDK (plataforma 36, NDK r27, CMake 3.22) — o Gradle baixa
o resto.

### Assinatura

O release é assinado com `keystore/andmtr.jks`, uma chave versionada de propósito, com senha
pública (`andmtr-public`, alias `andmtr`). Ela existe para que todo build do app — CI, clone
novo, sua máquina — saia com **a mesma assinatura**, de modo que uma release instala por cima da
anterior em vez de exigir desinstalar e perder as preferências.

Sendo pública, essa chave não prova quem gerou o APK. Qualquer publicação séria (Play Store,
distribuição para terceiros) precisa de chave privada: crie um `keystore.properties` na raiz — ele
é ignorado pelo git e tem precedência sobre a chave do projeto.

```properties
storeFile=/caminho/para/minha.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Trocar de chave muda a assinatura, então quem já tem o app instalado vai precisar desinstalar
antes de atualizar.

## Publicando uma versão

O APK anexado a uma release é sempre o que a CI compilou do fonte etiquetado. Duas formas de
disparar:

- empurrar uma tag `v*` (`git tag v1.0.2 && git push origin v1.0.2`); ou
- rodar o workflow **Build APK** pela aba Actions marcando a opção `publish` — a tag é criada no
  commit que aquele run compilou.

O nome da tag e da release saem do `versionName` em `app/build.gradle.kts`, então é lá que a
versão é levantada (junto do `versionCode`, que o Android exige que só cresça).

## Estrutura

```
app/src/main/cpp/          motor de sondagem em C (andmtr_core.c) + ponte JNI
app/src/main/java/.../core motor MTR, estatísticas por salto, DNS reverso, relatórios
app/src/main/java/.../ui   tela e widgets no estilo Win32 (Compose, sem Material)
tools/trace_cli.c          harness de linha de comando do motor, para rodar no PC
```

## Licença

GPL-2.0-or-later, como o WinMTR e o mtr originais. O código aqui é original — o que se preservou
foi o comportamento e o layout. Veja [LICENSE](LICENSE).

WinMTR é de Appnor MSP; mtr é de Matt Kimball e Roger Wolff. Este projeto não é afiliado a nenhum
dos dois.

---

<details>
<summary>English</summary>

AndMTR is a WinMTR clone for Android: same workflow, same nine columns, same box-drawn report,
no root required. Probes are sent from an unprivileged ICMP socket (or UDP as a fallback) with a
fixed TTL, and router replies are read back from the Linux error queue via `IP_RECVERR` /
`SO_EE_OFFENDER` — the same trick unprivileged `traceroute` uses. Options cover interval, ping
size, max hops, timeout, name resolution, probe type and IP version. Reports copy to the clipboard
or export to a file through the storage picker. Build with `./gradlew assembleRelease`; run the
tests with `./gradlew test`.

</details>

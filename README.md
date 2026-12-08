# Tarefas

Lista de tarefas para Android feita para ser o mais leve possível: **APK de ~25 KB**, uma tela só,
apenas APIs do próprio Android (sem AndroidX, sem Kotlin, sem bibliotecas e sem Gradle).
Tem data e hora por tarefa, contagem regressiva, avisos (com som escolhido por tarefa) e um widget.

**Baixar:** o APK assinado está em [Releases](https://github.com/JoaoVictorDamascenoPimenta/tarefas-android/releases/latest).
No celular, abra o arquivo e permita a instalação quando o Android pedir.

## Como usar

- Digite em **Nova tarefa** e toque em **+** ou no Enter do teclado (o teclado fica aberto para a próxima).
- **Toque** numa tarefa para marcar ou desmarcar como concluída.
- **Toque e segure** para editar, agendar ou excluir:
  - **📅 Definir data e hora** abre o calendário (de hoje em diante) e depois o relógio.
  - Com a data marcada, escolha o **aviso**: na hora; 5, 10, 15 ou 30 min antes; 1 hora ou 1 dia antes; ou sem aviso.
  - **🎵 Som do aviso** abre o seletor de arquivos para escolher um áudio do celular para essa tarefa
    (**✕** ao lado volta ao som padrão).
  - **✕** ao lado da data tira a data.
- Uma tarefa com data mostra **quanto falta** (⏱ 1:23:45) e, ao lado, **a data e a hora marcadas**; 🔔 indica aviso ligado.
  Passou da hora sem concluir, a linha fica vermelha: *Atrasada*.
- As tarefas com data ficam no topo, da mais próxima para a mais distante; as sem data vêm depois, na ordem em que foram criadas.
- O **aviso** é uma notificação com o tempo que falta contando e o botão **Concluir**.
  - Com um **som escolhido**, ele toca como um despertador: no volume de alarme, mesmo com o celular no modo vibrar.
    Toca até o fim do arquivo ou até você abrir a barra de notificações ou tocar no aviso (prefira áudios curtos).
  - Com o **som padrão**, é uma notificação comum: no modo vibrar, só vibra. Esse som pode ser trocado em
    Configurações → Apps → Tarefas → Notificações → Lembretes.
- **Widget "Próxima tarefa"**: ⋮ → **Adicionar widget à tela inicial** (ou pela lista de widgets do launcher).
  Mostra a contagem regressiva até a próxima tarefa com data, o texto e a hora marcada. Tocar nele abre o app.
- **⋮ → Limpar concluídas** apaga as tarefas marcadas.
- O número de pendentes aparece abaixo do título. O tema segue o modo claro/escuro do sistema.

Funciona do Android 8 em diante.

## Como funcionam os avisos e o widget

- Um único alarme exato fica marcado para o próximo acontecimento: um aviso, a hora da próxima tarefa
  (o widget passa para a seguinte) ou a meia-noite (no widget, "amanhã" vira "hoje"). Quando ele toca, o app
  mostra os avisos, atualiza o widget e marca o alarme seguinte.
- A contagem do widget e da notificação é um cronômetro que o próprio Android anima: o app não acorda a cada segundo.
- O alarme é refeito quando o celular reinicia, quando o app é atualizado e quando a hora ou o fuso mudam.
- Do Android 8 em diante, o som de uma notificação é do seu canal: cada arquivo escolhido ganha um canal
  "Alarme: *arquivo*" (aparece nas configurações de notificação do app), e os canais de sons que nenhuma tarefa usa
  mais são apagados. O app guarda a permissão de ler o arquivo; se o arquivo for apagado, o aviso toca o som padrão.
- Permissões: `SCHEDULE_EXACT_ALARM` (aviso na hora exata; se ela for negada, o Android pode atrasar o aviso
  alguns minutos) e `RECEIVE_BOOT_COMPLETED` (refazer o alarme depois de reiniciar).

## Compilar e instalar

Precisa do Android SDK (build-tools 36 e platform 36) e de um JDK 17+. Os caminhos ficam no topo do `build.ps1`.

```powershell
.\build.ps1            # gera Tarefas.apk
.\build.ps1 -Instalar  # gera, instala no celular via adb e abre o app
```

Etapas: aapt2 (manifesto e recursos; gera o `R.java`) → javac → R8 (encolhe o dex) → aapt (põe o dex no APK) → zipalign → apksigner (assinaturas v2 + v3).

## Arquivos

| Arquivo | O que é |
|---|---|
| `src/app/tarefas/Main.java` | A tela: lista, contadores e o diálogo de edição com calendário |
| `src/app/tarefas/Task.java` | A tarefa, a gravação e a conversão dos dados da versão 1 |
| `src/app/tarefas/Widget.java` | O widget, os avisos e o alarme que os dispara |
| `AndroidManifest.xml` | Manifesto |
| `res/drawable/ic.xml` | Ícone adaptativo em vetor |
| `res/drawable/ic_notif.xml` | Ícone dos avisos na barra de status |
| `res/layout/widget.xml`, `res/xml/widget_info.xml`, `res/drawable/widget_bg.xml` | Widget |
| `res/values*/styles.xml` | Tema (claro/escuro do sistema) |
| `r8.pro` | Regras do R8 |
| `chave.jks` | Chave de assinatura (senha `android`), fora do git |

**Guarde o `chave.jks` fora do git.** Sem ele, uma versão nova não instala por cima da antiga: seria preciso desinstalar, e as tarefas seriam perdidas.
Num clone novo, o `build.ps1` cria uma chave nova sozinho; um APK assinado com ela só instala depois de desinstalar a versão antiga.

## Onde ficam os dados

Numa SharedPreference (`shared_prefs/tarefas.xml`), na chave `dados`: uma lista em JSON com um objeto por tarefa,
com `i` (número da tarefa), `t` (texto), `d` (concluída), `w` (data e hora marcadas, em milissegundos; 0 = sem data),
`a` (avisar quantos minutos antes; -1 = sem aviso), `n` (o aviso já foi mostrado) e, quando há som escolhido,
`s` (endereço `content://` do arquivo) e `sn` (nome do arquivo).

Ao atualizar da versão 1, a lista antiga (chave `lista`, uma tarefa por linha) é convertida sozinha e continua no arquivo como cópia de segurança.

# Tarefas

Lista de tarefas para Android feita para ser o mais leve possível: **APK de ~12,5 KB**, uma tela só,
apenas APIs do próprio Android (sem AndroidX, sem Kotlin, sem bibliotecas e sem Gradle).
Aberto, usa ~19 MB de RAM (PSS medido no Galaxy S6 com LineageOS 19.1).

**Baixar:** o APK assinado está em [Releases](https://github.com/JoaoVictorDamascenoPimenta/tarefas-android/releases/latest).
No celular, abra o arquivo e permita a instalação quando o Android pedir.

## Como usar

- Digite em **Nova tarefa** e toque em **+** ou no Enter do teclado (o teclado fica aberto para a próxima).
- **Toque** numa tarefa para marcar ou desmarcar como concluída.
- **Toque e segure** para editar ou excluir.
- **⋮ → Limpar concluídas** apaga as tarefas marcadas.
- O número de pendentes aparece abaixo do título. O tema segue o modo claro/escuro do sistema.

Funciona do Android 8 em diante.

## Compilar e instalar

Precisa do Android SDK (build-tools 36 e platform 36) e de um JDK 17+. Os caminhos ficam no topo do `build.ps1`.

```powershell
.\build.ps1            # gera Tarefas.apk
.\build.ps1 -Instalar  # gera, instala no celular via adb e abre o app
```

Etapas: aapt2 (manifesto e recursos) → javac → R8 (encolhe o dex) → aapt (põe o dex no APK) → zipalign → apksigner (assinaturas v2 + v3).

## Arquivos

| Arquivo | O que é |
|---|---|
| `src/app/tarefas/Main.java` | O app inteiro |
| `AndroidManifest.xml` | Manifesto |
| `res/drawable/ic.xml` | Ícone adaptativo em vetor |
| `res/values*/styles.xml` | Tema (claro/escuro do sistema) |
| `r8.pro` | Regras do R8 |
| `chave.jks` | Chave de assinatura (senha `android`), fora do git |

**Guarde o `chave.jks` fora do git.** Sem ele, uma versão nova não instala por cima da antiga: seria preciso desinstalar, e as tarefas seriam perdidas.
Num clone novo, o `build.ps1` cria uma chave nova sozinho; um APK assinado com ela só instala depois de desinstalar a versão antiga.

## Onde ficam os dados

Numa SharedPreference (`shared_prefs/tarefas.xml`), uma tarefa por linha: `0` (pendente) ou `1` (concluída) seguido do texto.

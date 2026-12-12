# PRO DRUMS MOBILE

Bateria virtual para Android 8.0+ (interface em Java, motor de áudio em C++ sobre AAudio).

## Como gerar o APK (sem instalar nada)

1. Crie uma conta em github.com e um repositório novo (botão **New**).
2. No repositório, use **uploading an existing file** e arraste **o conteúdo** desta pasta
   (não a pasta em si). Confirme em **Commit changes**.
3. Confira se a pasta `.github` foi enviada. Se não foi (no Mac ela fica oculta: Cmd+Shift+.),
   use **Add file > Create new file**, nome `.github/workflows/build.yml`, e cole o conteúdo do arquivo.
4. Abra a aba **Actions**, clique em **Gerar APK** e aguarde (se não iniciar sozinho: **Run workflow**).
5. Na execução concluída, baixe **ProDrumsMobile-apk**, extraia e instale o `app-debug.apk`
   no celular (permita "instalar apps desconhecidos").

Se a compilação falhar, copie a mensagem de erro em vermelho e peça a correção.

No Android Studio: rode `python3 tools/build_kits.py` (precisa de git, ffmpeg e numpy) e abra o projeto.

## Como tocar

- **Intensidade:** centro da peça = forte; quanto mais perto da borda, mais fraco (ghost notes).
- **Caixa:** anel externo, metade de cima = rimshot; metade de baixo = cross-stick.
- **Hi-hat:** borda do "HH Aberto" = meio aberto. Segurando o pedal, o aberto soa fechado.
- **Gravar:** cada gravação vira uma pista; a próxima é tocada por cima. Com o metrônomo ligado,
  a primeira pista é arredondada para compassos inteiros.
- **Mixer > nome da peça:** afinação, sustentação, panorama, troca de som e importação de samples
  (vários arquivos = camadas de intensidade, em ordem alfabética, do fraco ao forte).
- Para menor latência, use fone com fio e feche outros apps.

## Os kits

| Kit | Bateria gravada | Tratamento |
|---|---|---|
| Acoustic Studio | Virtuosity Drums | natural |
| Funk | Virtuosity Drums | afinação alta, sustentação curta |
| Rock | Big Rusty Drums | leve saturação |
| Vintage | Big Rusty Drums | afinação baixa, menos agudos |
| Gospel Drums | Unruly Drums | caixa alta, mais brilho |
| Metal | Unruly Drums | curto, brilhante, saturado |
| Electronic | Unruly Drums | acústica processada (não é bateria eletrônica sampleada) |
| Jazz | Swirly Drums (cross-stick e bell de outras) | natural |

Samples da Versilian Studios (Virtuosity Drums) e Karoryfer Samples, todos CC0 1.0 (domínio público),
obtidos de github.com/sfzinstruments em revisões fixas.

## Ainda não incluído

Abafar pratos com o dedo (choke), saída MIDI, faixas de acompanhamento prontas (você importa as suas).

## Testes

    g++ -std=c++17 -O2 -pthread -I app/src/main/cpp tests/engine_test.cpp -o /tmp/t && /tmp/t

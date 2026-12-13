# V-DRUMS

Bateria virtual para Android 8.0+ (interface em Java, motor de áudio em C++ sobre AAudio).

## Instalar no celular

Abra **Releases** neste repositório, baixe `V-DRUMS.apk` no celular e instale
(permita "instalar apps desconhecidos"). Android 8.0 ou mais recente.

Cada envio para o branch `main` compila, testa num Android emulado e publica um novo APK.
Capturas de tela e relatórios ficam no branch `ci-results`.

## Como tocar

- **Intensidade:** centro da peça = forte; quanto mais perto da borda, mais fraco (ghost notes).
- **Caixa:** anel externo, metade de cima = rimshot; metade de baixo = cross-stick.
- **Hi-hat:** borda do "HH Aberto" = meio aberto. Os sons de pedal e de ride bell continuam disponíveis por MIDI.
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

O ícone e a tela de abertura vêm de `art/v-drums.png` (`python3 tools/make_icons.py` regenera). O app abre sempre em paisagem.

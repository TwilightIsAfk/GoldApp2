# Gold Ship (protótipo)
App Android só da Gold Ship: ela anda pela sua tela, fala sozinha e comenta o app que você abre. Projeto de fã para uso pessoal. Ainda não testado em aparelho.

1. Crie um repositório NOVO, envie este conteúdo (com a pasta `.github`) e espere o Actions terminar.
2. Instale o APK em Releases (ou em Actions > build > Artifacts), abra o app e salve sua chave da API Gemini.
3. Toque em **Permitir ver qual app está aberto** e ligue o acesso para o Gold Ship (sem isso ela não comenta apps).
4. Toque em **Mostrar na tela** (permita aparecer sobre outros apps).
5. Arraste para mover; toque duplo para escrever para ela.

Animações (pasta `app/src/main/assets/gifs`): `parada` = quieta, `falar` = falando, `andar` e `correr` = passeando. A IA também pode escolher `gritar`, `comemorar`, `acenar`, `apaixonada`, `chorar` e `dancar`.

Leitura da tela (opcional, desligada por padrão): ligue o serviço de acessibilidade "Gold Ship (ler a tela)" nas configurações do Android e marque a caixa no app. Se o Android bloquear, use Configurações > Apps > Gold Ship > menu de 3 pontos > Permitir configurações restritas.

Privacidade: vão para o Google o que você escreve, o NOME do app aberto e, só com a leitura ligada, o texto visível da tela (até 1500 caracteres, sem campos de senha nem campos de digitação, com e-mails e números longos trocados por [email] e [número]). Apps da lista de ignorados (banco, senha...) nunca são enviados.

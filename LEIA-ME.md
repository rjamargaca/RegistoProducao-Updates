# Registo de Produção 5.0

Nova versão da app, com visual escuro ao estilo dos menus do iPhone.

## Dados

A v5.0 usa a mesma base de dados que a v4.8: `producao.db`, versão 4, com as tabelas `turnos` e `referencias`. Também usa as mesmas preferências (`organizador` → `notas` e `avisos`) e as mesmas fotografias (`foto_*.jpg`). Ao instalar por cima da v4.8, os turnos, obras, notas e avisos ficam todos lá.

## Compilar no PC

1. Descompacta esta pasta, por exemplo para `Ambiente de Trabalho\RegistoProducao_v5`. Não substituas a `RegistoProducao_Work`.
2. No Android Studio, faz **File › Open** e escolhe a pasta. Espera que o Gradle sincronize.
3. Faz **Build › Build App Bundle(s) / APK(s) › Build APK(s)**.
4. O APK fica em `app\build\outputs\apk\debug\app-debug.apk`.

A compilação de debug é assinada com a chave de debug do PC (`%USERPROFILE%\.android\debug.keystore`). Foi essa a chave usada na v4.8, por isso a atualização instala por cima.

**Importante:** se o Android disser que a app "entra em conflito com um pacote existente", **não desinstales** a versão antiga. Isso apagaria os dados. Significa que a v4.8 foi assinada com outra chave. Nesse caso, usa a mesma configuração de assinatura do projeto `RegistoProducao_Work`.

## Publicar a atualização

Cria uma release `v5.0` em `rjamargaca/RegistoProducao-Updates` com o ficheiro `RegistoProducao_v5.0.apk`. A v4.8 já instalada nos telemóveis vai detetá-la e propor a atualização sozinha.

## Novidades

**Visual**
- Fundo preto e células agrupadas, como nas Definições do iPhone.
- Títulos grandes, barra de separadores com ícones e folhas que sobem do fundo do ecrã.
- Cor de destaque à escolha: Lima (a original), Azul, Laranja, Verde, Roxo ou Rosa.

**Início**
- Saudação e relógio.
- Faixa da semana.
- Turno em curso com barra de progresso e tempo que falta.
- Produção de hoje e avisos do dia, incluindo os atrasados.

**Trabalho**
- Turno sugerido conforme a hora do dia.
- Datas e horas escolhidas com seletores, sem escrever AAAA-MM-DD.
- Botões − / + para as quantidades e taxa de defeitos calculada ao momento.
- Clientes recentes como atalhos.
- É possível editar e reabrir obras já concluídas.
- Lista de todos os turnos e eliminação de turnos.
- Pesquisa nas obras realizadas.

**Estatísticas**
- Vista por semana ou por mês, com gráfico.
- Peças boas, peças defeituosas, taxa de defeitos, média por dia e melhor dia.

**Avisos**
- Círculo para marcar como feito, como na app Lembretes.
- Agrupados em Atrasados, Hoje, Próximos e Concluídos.
- Prioridade com bandeira.

**Notas**
- Gravação automática ao sair da nota.
- Pesquisa e partilha de notas.
- Fotografias em tamanho real, reduzidas a 1600 px, em vez da miniatura da v4.8.

**Definições**
- Horários dos turnos editáveis.
- Cópia de segurança completa num único `.json`, com fotografias incluídas, e opção para a restaurar.
- Exportação CSV com o estado de cada obra.
- Procurar atualizações manualmente.

## Ficheiros

| Ficheiro | O que faz |
|---|---|
| `MainActivity.java` | Ecrãs, navegação, câmara, CSV, cópias de segurança e atualizações |
| `Ui.java` | Paleta iOS escura e componentes: grupos, linhas, botões, folhas, controlo segmentado |
| `Icon.java` | Ícones de linha desenhados em código |
| `BarChart.java` | Gráfico das estatísticas |
| `ProductionDb.java` | Base de dados, compatível com a v4.8 |
| `PhotoProvider.java` | Dá à câmara acesso para gravar a fotografia em tamanho real |

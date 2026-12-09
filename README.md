# Minha Biblioteca: diário de leitura

Aplicação desktop em **JavaFX** para organizar a biblioteca pessoal e registrar as leituras do ano: quais livros você tem, o que está lendo, em que página parou, o que anotou e quantos livros já leu em relação à sua meta.

> Trabalho final da disciplina de Programação Orientada a Objetos com JavaFX, no curso de Computação do IFRS.

## Integrantes

- **Klisman** ([@klismanmelo](https://github.com/klismanmelo)) <!-- TODO: nome completo -->
<!-- Se o trabalho for em dupla, adicione aqui o segundo integrante. -->

## Descrição do problema

Quem lê bastante costuma perder o controle do próprio acervo: compra um livro que já tem, esquece em que página parou, não lembra a frase que queria guardar e chega ao fim do ano sem saber quanto leu. Planilhas e aplicativos genéricos de anotações não ligam essas informações entre si.

## Objetivo da aplicação

Reunir em um só lugar:

- o **acervo** (livros, autores, capas, status e prioridade);
- o **diário de leitura** de cada livro (início, marcações de página, pausas, conclusão ou abandono);
- as **anotações e citações** feitas durante a leitura;
- o **resumo do ano**, com a meta de livros e as estatísticas de leitura.

## Principais funcionalidades

| Área | O que faz |
|---|---|
| **Início** | Livros em leitura no momento, com progresso e botão para marcar a página. |
| **Minha biblioteca** | Lista de livros em **capas** ou em **tabela** (TableView com ordenação por coluna), busca por título, autor, ISBN, gênero ou tag e filtro por status. |
| **Cadastro de livro** | Formulário com validação por campo, seleção de autores com sugestões, upload de capa, status, prioridade e avaliação. Serve para cadastrar e para editar. |
| **Detalhes do livro** | Dados do livro, leituras (1ª, 2ª…), histórico de páginas, anotações e citações (com favorita). Permite editar e excluir. |
| **Diário de leitura** | Iniciar leitura, marcar página (com minutos e comentário), pausar, retomar, concluir com avaliação ou abandonar. |
| **Autores** | CRUD completo de autores (ListView com busca e formulário). Um autor que ainda tem livros não pode ser excluído. |
| **Meu ano** | Meta anual de livros, progresso, páginas e minutos lidos, livros concluídos e gráfico mensal. |

Todas as ações têm **confirmação** antes de excluir, **mensagem de sucesso** (um aviso que aparece no rodapé e some sozinho) e **mensagem de erro** compreensível quando algo falha.

### Fluxo principal: leitura de um livro

O fluxo que envolve várias entidades é o **diário de leitura**:

1. O usuário inicia uma leitura de um `Book`. Uma `Reading` é criada e o status do livro passa a *Lendo*.
2. A cada sessão, ele marca a página. É criado um `ReadingLog` e a página atual da `Reading` é atualizada.
3. Durante a leitura, ele registra `Note` e `Quote` ligadas ao livro e à leitura.
4. Ao concluir, a `Reading` recebe data final e avaliação, e o `Book` passa a *Concluído* com a mesma avaliação.

Cada passo que altera mais de uma entidade é executado em **uma única transação** (`ReadingRepository.inTransaction`). Se algo falhar, é feito **rollback** e nada fica pela metade.

## Tecnologias utilizadas

- **Java 21**
- **JavaFX 21** (controls e FXML), com telas criadas em FXML e editáveis no Scene Builder
- **JPA (Jakarta Persistence 3.2)** com **Hibernate ORM 7**
- **SQLite** (driver `sqlite-jdbc` e `hibernate-community-dialects`)
- **Maven** (com Maven Wrapper)
- **JUnit 5** para os testes da camada de serviço

## Conceitos da disciplina aplicados

| Conceito | Onde aparece |
|---|---|
| ObservableList, FilteredList, SortedList | `LibraryController` (livros) e `AuthorsController` (autores) |
| Bindings | Contador de livros e de autores (`createStringBinding` sobre as listas), estado vazio (`Bindings.isEmpty`), predicado do filtro (`createObjectBinding`), alternância capas/tabela, título do formulário (`Bindings.when`), contador de caracteres e botões Salvar/Excluir habilitados conforme o formulário |
| Listeners | Atualização dos cards quando a lista muda (`ListChangeListener`), seleção de autor, ano escolhido e campos do formulário |
| TableView, ListView, ComboBox, TextField, TextArea, Alert, DatePicker, TabPane, ToggleButton | Biblioteca, autores, formulários e diálogos |
| Lambdas e Streams | Filtros e busca, totais do diário (`mapToInt().sum()`), estatísticas do ano (`YearService`), agrupamentos e ordenações |
| Relacionamentos JPA | `@ManyToMany` (Book ↔ AuthorBook), `@ManyToOne` / `@OneToMany` (Reading → Book, ReadingLog → Reading, Note/Quote → Book) |
| Tratamento de exceções | `ValidationException` com erro por campo, rollback em todos os repositories e erros de banco mostrados em `Alert` sem fechar o app |
| Execução em segundo plano | `FxAsync` roda o acesso ao banco fora da thread da interface |

## Estrutura do projeto

```
src/main/java/ifrs/computacao/biblioteca/
├── App.java / Launcher.java     # inicialização do JavaFX
├── bdConections/                # persistência: JpaUtil (EntityManagerFactory)
├── models/                      # entidades JPA e enums
├── repository/                  # acesso a dados com JPA (Book, AuthorBook, Reading)
├── service/                     # regras de negócio e validação
├── controller/                  # controllers das telas e diálogos
├── navigation/                  # troca de páginas dentro da janela principal
└── util/                        # capas, tarefas em segundo plano e avisos (Toast)

src/main/resources/
├── META-INF/persistence.xml     # configuração da JPA
└── ifrs/computacao/biblioteca/views/
    ├── *.fxml                   # telas
    └── styles/*.css             # identidade visual

src/test/java/...                # testes JUnit dos services
docs/                            # diagrama de classes e prints
```

As camadas seguem o caminho **controller → service → repository → JPA/SQLite**. Os controllers não acessam o banco diretamente.

## Como configurar e executar

**Pré-requisitos:** JDK 21 instalado (`java -version`). Não é preciso instalar Maven nem banco de dados.

```bash
git clone https://github.com/klismanmelo/biblioteca-javafx.git
cd biblioteca-javafx

# macOS / Linux
./mvnw clean javafx:run

# Windows
mvnw.cmd clean javafx:run
```

Para rodar os testes:

```bash
./mvnw test
```

Pela IDE (IntelliJ), abra o projeto como Maven e execute a classe `ifrs.computacao.biblioteca.Launcher`.

## Banco de dados

- **SGBD:** SQLite, em um arquivo local chamado `biblioteca.db`, criado na pasta onde o app é executado.
- **Configuração:** `src/main/resources/META-INF/persistence.xml` (unidade `bdConections_biblioteca`).
- **Tabelas:** geradas automaticamente pelo Hibernate (`hibernate.hbm2ddl.auto = update`). Não há script SQL para rodar.
- **Tabelas criadas:** `books`, `authors`, `book_authors` (associação N:N), `readings`, `reading_logs`, `notes`, `quotes` e `reading_goals`.
- **Capas:** as imagens ficam na pasta `covers/`, ao lado do banco. O banco guarda apenas o caminho.
- **Dados de exemplo:** na primeira execução o app cadastra alguns autores e livros de exemplo, baixando as capas da Open Library. Sem internet, a importação tenta de novo na próxima abertura.
- `biblioteca.db` e `covers/` são dados locais e estão no `.gitignore`.

## Prints das principais telas

<!-- TODO: salvar os prints em docs/imagens/ com estes nomes -->

| Início | Biblioteca (capas) |
|---|---|
| ![Tela inicial](docs/imagens/tela-inicial.png) | ![Biblioteca em capas](docs/imagens/listagem.png) |

| Biblioteca (tabela) | Cadastro de livro |
|---|---|
| ![Biblioteca em tabela](docs/imagens/listagem-tabela.png) | ![Cadastro de livro](docs/imagens/cadastro.png) |

| Detalhes e diário de leitura | Autores |
|---|---|
| ![Detalhes do livro](docs/imagens/detalhes.png) | ![Autores](docs/imagens/autores.png) |

| Meu ano |
|---|
| ![Meu ano](docs/imagens/meu-ano.png) |

## Diagrama de classes

![Diagrama de classes](docs/diagrama-classes.png)

## Vídeo de apresentação

<!-- TODO: colocar o link do vídeo -->
🎬 [Assistir à apresentação](LINK_DO_VIDEO)

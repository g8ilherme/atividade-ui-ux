# Atividade de caixa branca — Autenticação JDBC

## 1. Introdução

Cenário 1: análise estática e estrutural de `AutenticacaoLegada`, código Java fornecido pelo docente. O objetivo é identificar problemas, modelar o fluxo original, derivar caminhos independentes e verificar uma refatoração mediante testes repetíveis. A pasta `original/` contém a transcrição do código-base da imagem, preservando seus comandos e numeração. A credencial literal é a do exemplo didático, não uma credencial real a ser utilizada.

## 2. Execução

Pré-requisito: JDK 8 ou superior (não apenas JRE). Não há dependências externas para os testes. Confira `java -version` e `javac -version`. No Windows, abra PowerShell na raiz:

```powershell
powershell -ExecutionPolicy Bypass -File .\testes\executar.ps1
```

No Linux/macOS:

```sh
sh testes/executar.sh
```

Também é possível compilar e executar diretamente:

```sh
mkdir build
javac -encoding UTF-8 -d build original/AutenticacaoLegada.java revisado/AutenticacaoRevisada.java testes/Testes.java
java -cp build Testes
```

O programa exercita ambas as versões com um driver JDBC falso registrado no `DriverManager` e uma fonte de conexão injetada no revisado. A saída de referência está em [execucao.txt](evidencias/execucao.txt), e o ambiente em [ambiente.txt](evidencias/ambiente.txt). Os quatro testes que falham no legado são demonstrações intencionais; não são resultados aprovados artificialmente. Para integração real, `AutenticacaoRevisada.porAmbiente()` usa `DB_URL`, `DB_USER` e `DB_PASSWORD`; é necessário disponibilizar o driver JDBC do banco no classpath, um esquema compatível e configurar as variáveis fora do repositório. Não foi executado banco real.

## 3. Etapa 1 — Análise estática

A planilha [PLANO_DE_TESTE.xlsx](PLANO_DE_TESTE.xlsx) contém a inspeção na aba **CAIXA BRANCA (ESTÁTICO)**. A avaliação conserva as perguntas do modelo e acrescenta verificações específicas. Nas colunas originais, foram incluídos método/linha, categoria, severidade justificada, risco e ação recomendada.

Principais achados:

- Crítica: SQL montado por concatenação (24–25), permitindo que a entrada interfira na sintaxe da consulta; estado de autenticação persistente (8–9, 29–36), que pode autorizar uma tentativa inválida após uma válida.
- Alta: credenciais privilegiadas literais (14), retorno de conexão nula e exceções ignoradas (12–19, 27–35), ausência de fechamento JDBC (23–28) e provável comparação de senha sem hash (25; esquema não fornecido).
- Média: falta de validação de entrada (22–25), responsabilidades misturadas (11–36) e estado mutável compartilhável.
- Baixa: documentação limitada; nomenclatura é razoável, não há laços ou variáveis locais usadas antes de inicialização. Não foi fornecido padrão corporativo de arquitetura/documentação.

A conexão é aberta em `abrirConexao()` antes do bloco try de `autenticar()`. Se a abertura falhar, a primeira função devolve null; a segunda tenta criar um Statement, captura a NullPointerException e retorna a flag antiga. Se a consulta não produzir registros, a flag e o nome também não são limpos. O getter apenas devolve o atributo e não necessita de grafo.

## 4. Etapa 2 — Grafos de fluxo de controle do original

### 4.1 abrirConexao()

![Grafo de abrirConexao](diagramas/conexao.png)

Fonte editável: [Graphviz DOT](diagramas/conexao.dot).

Arestas: A1→A2, A2→A3, A3→A5, A3→A4, A4→A5, A5→A6.

### 4.2 autenticar(usuario, senha)

![Grafo de autenticar](diagramas/autenticar.png)

Fonte editável: [Graphviz DOT](diagramas/autenticar.dot).

Arestas: B1→B2, B2→B3, B3→B4, B4→B5, B5→B6, B6→B7, B7→B9, B5→B9, B3→B8, B4→B8, B5→B8, B6→B8, B8→B9, B9→B10.

**Convenção:** blocos sequenciais sem bifurcação são agrupados; entrada e saída são nós separados. Arestas vermelhas representam exceções. Em A3, modela-se SQLException na abertura (incluindo ausência de driver ou falha de acesso); em B3, SQLException ou NullPointerException; em B4, B5 e B6, SQLException nas operações JDBC. Exceções do mesmo ponto que levam ao mesmo catch são agrupadas numa aresta. Não se modelam falhas da JVM, como falta de memória, nem exceções externas aos blocos try; a atribuição da flag não é tratada como operação excepcional. Não há switch, break ou laços no código-base; os returns levam à saída. Em códigos com switch, cada saída distinta de seleção acrescentaria um ramo, considerando default ou ausência de correspondência, e o término de um laço seria uma saída da decisão.

## 5. Complexidade ciclomática

Fórmula: V(G) = E − N + 2P, sendo P = 1 para cada grafo conectado.

| Método | N | E | P | Cálculo | V(G) | Verificação alternativa |
|---|---:|---:|---:|---|---:|---|
| abrirConexao | 6 | 6 | 1 | 6 − 6 + 2 | 2 | 1 + 1 desvio excepcional |
| autenticar | 10 | 14 | 1 | 14 − 10 + 2 | 6 | 1 + 1 decisão if + 4 desvios excepcionais |

A verificação alternativa soma 1 aos ramos adicionais de cada nó (grau de saída − 1). B5 possui três saídas: verdadeiro, falso e exceção; portanto, contribui com 2. Os demais nós com desvio excepcional contribuem com 1 cada. O critério que ignora exceções teria V=1 e V=2, respectivamente, mas não representa os grafos adotados neste relatório.

## 6. Caminhos básicos independentes

| ID | Sequência | Condição |
|---|---|---|
| A-P1 | A1-A2-A3-A5-A6 | Abertura bem-sucedida |
| A-P2 | A1-A2-A3-A4-A5-A6 | Abertura lança exceção; retorna null |
| B-P1 | B1-B2-B3-B4-B5-B6-B7-B9-B10 | Consulta encontra registro |
| B-P2 | B1-B2-B3-B4-B5-B9-B10 | Consulta não encontra registro |
| B-P3 | B1-B2-B3-B8-B9-B10 | Falha na criação do Statement (inclusive conexão nula) |
| B-P4 | B1-B2-B3-B4-B8-B9-B10 | Falha em executeQuery |
| B-P5 | B1-B2-B3-B4-B5-B8-B9-B10 | Falha em next |
| B-P6 | B1-B2-B3-B4-B5-B6-B8-B9-B10 | Falha em getString |

Cada caminho após o primeiro acrescenta ao menos uma aresta não presente nos anteriores, demonstrando independência linear dos vetores de incidência. A quantidade é igual a V(G) de cada método. Não se trata de enumerar todas as combinações de estados ou entradas; não há iterações no original.

## 7. Matriz de testes e resultados

Os casos L referem-se ao legado; R, à revisão. Os caminhos são os do original; os testes revisados não recebem indevidamente os identificadores dos grafos antigos. Para entradas de credenciais, `ana/teste` representa valores fictícios. O driver simulado decide se existe registro ou se há falha, independentemente do conteúdo da consulta. L08/R09 verificam separação entre dados e SQL, não executam injeção real. O esperado em L02 descreve o comportamento estrutural legado (retornar null), enquanto R-conexao verifica o contrato corrigido (propagar SQLException).

| ID | Método | Caminho | Entrada | Pré-condição | Esperado | Observado | Situação | Evidência |
|---|---|---|---|---|---|---|---|---|
| L01 | abrirConexao | A-P1 | sem parâmetros | driver retorna conexão | true | true | PASSOU | [log](evidencias/execucao.txt) |
| L02 | abrirConexao | A-P2 | sem parâmetros | driver lança SQLException | null | null | PASSOU | [log](evidencias/execucao.txt) |
| L03 | autenticar | A-P1/B-P1 | ana/teste | instância nova; registro presente | true | true | PASSOU | [log](evidencias/execucao.txt) |
| L04 | autenticar | B-P1 | ana/teste | após L03; contador de close | 3 | 0 | FALHOU | [log](evidencias/execucao.txt) |
| L05 | autenticar | B-P2 | ana/errada | mesma instância após sucesso; sem registro | false | true | FALHOU | [log](evidencias/execucao.txt) |
| L06 | getUltimoUsuario | B-P2 | sem parâmetros | após L05 | (vazio) | Pessoa Teste | FALHOU | [log](evidencias/execucao.txt) |
| L07 | autenticar | B-P2 | ana/errada | instância nova; sem registro | false | false | PASSOU | [log](evidencias/execucao.txt) |
| L-conexao | autenticar | A-P2/B-P3 | ana/teste | instância nova; falha simulada em conexao | false | false | PASSOU | [log](evidencias/execucao.txt) |
| L-statement | autenticar | B-P3 | ana/teste | instância nova; falha simulada em statement | false | false | PASSOU | [log](evidencias/execucao.txt) |
| L-query | autenticar | B-P4 | ana/teste | instância nova; falha simulada em query | false | false | PASSOU | [log](evidencias/execucao.txt) |
| L-next | autenticar | B-P5 | ana/teste | instância nova; falha simulada em next | false | false | PASSOU | [log](evidencias/execucao.txt) |
| L-nome | autenticar | B-P6 | ana/teste | instância nova; falha simulada em nome | false | false | PASSOU | [log](evidencias/execucao.txt) |
| L08 | autenticar | B-P2 | O'Neil/teste | sem registro; verificar entrada incorporada ao SQL | false | true | FALHOU | [log](evidencias/execucao.txt) |
| R01 | autenticar | revisado | ana/teste | registro presente | true | true | PASSOU | [log](evidencias/execucao.txt) |
| R02 | autenticar | revisado | ana/teste | após R01; contador de close | 3 | 3 | PASSOU | [log](evidencias/execucao.txt) |
| R03 | autenticar | revisado | ana/errada | mesma instância após sucesso; sem registro | false | false | PASSOU | [log](evidencias/execucao.txt) |
| R04 | getUltimoUsuario | revisado | sem parâmetros | após R03 | (vazio) | (vazio) | PASSOU | [log](evidencias/execucao.txt) |
| R05 | autenticar | revisado | null/teste | fonte disponível | false | false | PASSOU | [log](evidencias/execucao.txt) |
| R06 | autenticar | revisado | espaço/teste | fonte disponível | false | false | PASSOU | [log](evidencias/execucao.txt) |
| R07 | autenticar | revisado | ana/vazia | fonte disponível | false | false | PASSOU | [log](evidencias/execucao.txt) |
| R08 | autenticar | revisado | ana/null | fonte disponível | false | false | PASSOU | [log](evidencias/execucao.txt) |
| R09 | autenticar | revisado | O'Neil/teste | sem registro; verificar SQL e parâmetro | true | true | PASSOU | [log](evidencias/execucao.txt) |
| R-conexao | autenticar | revisado | ana/teste | falha simulada em conexao | SQLException | SQLException | PASSOU | [log](evidencias/execucao.txt) |
| R-statement | autenticar | revisado | ana/teste | falha simulada em statement | SQLException | SQLException | PASSOU | [log](evidencias/execucao.txt) |
| R-query | autenticar | revisado | ana/teste | falha simulada em query | SQLException | SQLException | PASSOU | [log](evidencias/execucao.txt) |
| R-next | autenticar | revisado | ana/teste | falha simulada em next | SQLException | SQLException | PASSOU | [log](evidencias/execucao.txt) |
| R-nome | autenticar | revisado | ana/teste | falha simulada em nome | SQLException | SQLException | PASSOU | [log](evidencias/execucao.txt) |
| R10 | autenticar | revisado | ana/teste | executeQuery lança; verificar fechamento | 2 | 2 | PASSOU | [log](evidencias/execucao.txt) |
**Resultado:** 28 verificações executadas, 24 passaram e 4 falharam. No legado: 9 passaram e 4 falharam. Na revisão: 15 passaram e nenhuma falhou. As falhas L04, L05, L06 e L08 demonstram respectivamente ausência de fechamento, autenticação residual, nome residual e concatenação da entrada ao SQL. R02, R03, R04 e R09 verificam as correções correspondentes.

## 8. Etapa 3 — Correções e comparação

| Aspecto | Original | Revisado |
|---|---|---|
| Segurança SQL | Concatenação | PreparedStatement com parâmetros |
| Estado | Flag persistente; nome anterior | Flag eliminada; nome limpo antes de cada tentativa |
| Recursos | Sem close | Try-with-resources, inclusive em erros |
| Exceções | Captura genérica vazia | SQLException propagada ao chamador |
| Configuração | URL e credenciais literais | Fonte injetável e variáveis de ambiente |
| Validação | Nenhuma | Rejeição de nulos, usuário em branco e senha vazia |
| Organização | Acesso JDBC e configuração acoplados | Contrato de fonte de conexão separado e nomes claros |

A revisão não tem como objetivo reduzir V(G). Considerando apenas decisões explícitas e os operandos de curto-circuito, abrirConexao tem V=1 e autenticar tem V=6 (quatro testes de validação e um teste de resultado, mais 1). Essa contagem **não** incorpora os fluxos implícitos de fechamento e propagação de exceções do try-with-resources, portanto não é diretamente comparável aos valores 2 e 6 dos grafos originais com exceções. A melhora decorre da segurança e previsibilidade, não da contagem isolada.

## 9. Limitações e estratégias de simulação

O teste utiliza proxies dinâmicos de Connection, Statement, PreparedStatement e ResultSet. O driver falso intercepta a URL original, sem conexão de rede. Assim, falhas difíceis de provocar num banco real (next, getString, criação de comando e consulta) são reproduzidas deterministicamente. Os contadores verificam chamadas de close, não o consumo de recursos do servidor. Não foram validados sintaxe MySQL, desempenho, concorrência, permissões, TLS, armazenamento real de senhas ou falhas de close. A revisão preserva a consulta de comparação de senha para compatibilidade com o esquema original desconhecido; não constitui autenticação de produção. Uma evolução necessária é migrar senhas para hashes com salt e algoritmo adequado, revisar privilégios e usar resultado imutável em vez de estado compartilhado. Testes de integração com banco descartável e dados fictícios complementariam a cobertura.

## 10. Conclusão e referências

A inspeção e os testes confirmaram falhas de estado, uso de recursos e construção de consultas. Os grafos do legado permitiram identificar dois caminhos básicos de abertura de conexão e seis de autenticação. A refatoração passou em todas as verificações revisadas executadas, com as limitações descritas. O código-base foi mantido separado para permitir comparação e reprodução.

Referência primária: enunciado e código-base fornecidos pelo docente. Referências complementares para consulta: documentação Java de [PreparedStatement](https://docs.oracle.com/javase/8/docs/api/java/sql/PreparedStatement.html), [try-with-resources](https://docs.oracle.com/javase/tutorial/essential/exceptions/tryResourceClose.html) e [Graphviz DOT](https://graphviz.org/doc/info/lang.html).

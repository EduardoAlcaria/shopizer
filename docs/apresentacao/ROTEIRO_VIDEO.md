# Roteiro do vídeo: T3, testes do checkout do Shopizer

## Antes de tudo: a ideia em 3 frases

1. O Shopizer é uma loja virtual em Java. A parte mais difícil dele é **fechar a conta do carrinho**: somar produtos, aplicar cupom, somar frete e calcular imposto.
2. Os testes que já vinham no projeto **quase não testam isso**. Um terço está desligado, e todos os testes de pedido, frete, imposto e cupom estão com `@Ignore`.
3. A gente escreveu 52 testes novos em 3 níveis (unitário, integração e sistema). **40 passaram e 12 falharam**, e cada falha mostra um defeito real do sistema. São 7 defeitos.

Se os quatro entenderem essas 3 frases, entendem o trabalho inteiro. O resto são detalhes.

---

## O que o enunciado pede e onde está

| Pedido do enunciado | Slide | Quem fala |
|---|---|---|
| Introdução: sistema, onde está o código, frameworks, como rodar | 1, 2 | Eduardo |
| Análise crítica dos testes existentes | 3, 4 | Arthur |
| Objetivo: jornada de usuário | 5 | Ethan |
| Casos de teste: técnicas da disciplina | 6, 7 | Ethan |
| **Demonstrar a execução dos testes em vídeo** | 8, 9 | Eduardo |
| Resultado: defeitos encontrados | 10 | Isadora |
| Encerramento | 11 | Todos |

**O que não pode faltar:**
- O vídeo **precisa mostrar os testes rodando**. É o único item que o enunciado pede no vídeo.
- Os quatro falam o próprio nome no começo.
- O link vai no YouTube como **não listado**, e o link do vídeo entra na linha 7 do `RELATORIO.md`.
- Entrega no Moodle até **01/12/2026**, com o relatório, o link do vídeo e o link do fork.

**Como usar este roteiro:** não decorem. Leiam, entendam e falem do seu jeito. As frases abaixo são só um modelo.

**Preparação:**
- Slides: abrir `slides.html` no navegador, apertar **F** (tela cheia), navegar com **← →**.
- Testes: rodar **uma vez antes de gravar**. O primeiro build baixa todas as dependências e demora.
- **Só o Eduardo mexe no IntelliJ e no terminal.** Os outros falam enquanto ele mostra a tela.
- Deixar aberto no IntelliJ: `TaxServiceImpl.java` (linha 119) e `PromoCoupon.drl`.
- Deixar o terminal já na pasta `shopizer`, com o JDK 11 ativo (`java -version` mostra 11).

---

## Bloco 1: O sistema (~1,5 min)

### Slide 1, capa · Eduardo

> "Oi, eu sou o Eduardo Alcaria Lopes."
>
> "Eu sou o Arthur Pimentel." *(Arthur fala o próprio nome)*
>
> "Eu sou o Ethan Soares." *(Ethan fala o próprio nome)*
>
> "E eu sou a Isadora Spode." *(Isadora fala o próprio nome)*
>
> "Esse é o nosso T3 de Verificação e Validação. A gente testou o checkout do Shopizer: cupom, frete e impostos."

### Slide 2, o sistema · Eduardo

> "O Shopizer é uma loja virtual de código aberto, feita em Java com Spring Boot.
> Ele tem catálogo, carrinho, pedidos, pagamento e uma API REST."

> "A gente escolheu ele porque tem regra de negócio de verdade, não é só cadastro.
> Tem imposto por país e por província, imposto em cima de imposto, cupom de desconto com regras no Drools e frete."

> "Pra testar, o projeto usa JUnit 4 e 5, Spring Boot Test, Mockito e o banco H2 em memória.
> O nosso código está num fork no GitHub, na branch 3.2.7. As instruções pra compilar e rodar estão no relatório."

---

## Bloco 2: Os testes que já existiam (~2 min)

### Slide 3, os números · Arthur

> "Primeiro a gente rodou os testes que já vinham no projeto. São 61 casos."

> "Desses, 21 estão desligados, com `@Ignore` ou `@Disabled`. Isso é 34%, um terço da suíte."

> "E o pior é quais estão desligados: os de pedido, de nota fiscal, de frete e de imposto.
> Ou seja, a parte mais importante de uma loja, que é calcular quanto o cliente paga, tem **zero** testes rodando."

*(se der tempo, o Eduardo mostra no IntelliJ o `@Ignore` em `OrderTest.java`)*

### Slide 4, os problemas · Arthur

> "Além disso, a gente achou outros problemas."

> "Quase não tem teste unitário. Quase todo teste sobe o Spring inteiro e o banco. Fica lento, e quando falha é difícil saber onde."

> "As asserções são fracas. A maioria só confere se a resposta não é nula ou se o HTTP deu 200.
> O `ProductTest` tem 681 linhas e só 3 asserções."

> "Tem teste que depende da ordem: usa `@Order` e uma variável `static` compartilhada. Se rodar um sozinho, quebra."

> "E não tem nenhuma técnica de projeto de casos, nem partição de equivalência, nem valor-limite. Sempre o caminho feliz, com um valor só."

**Resumo pra lembrar:** *a suíte original roda o código, mas quase não detecta defeito.*

---

## Bloco 3: O que a gente testou (~2,5 min)

### Slide 5, a jornada · Ethan

> "A jornada que a gente escolheu é fechar a conta do carrinho."

> "Escrita como história de usuário: como cliente da loja, quero montar o carrinho, aplicar um cupom e ver o total com frete e impostos, pra saber quanto vou pagar antes de finalizar."

> "Os critérios de aceitação são: o subtotal é preço vezes quantidade; o cupom dá a porcentagem da regra; o total é subtotal menos desconto, mais frete, manuseio e impostos; o imposto usa o endereço certo; e tudo arredonda pra 2 casas."

> "E essa jornada não estava coberta por nenhum teste do projeto, porque os testes de pedido estão desligados."

### Slide 6, técnicas e níveis · Ethan

> "Pra projetar os casos a gente usou as técnicas da disciplina."

> "**Partição em classes de equivalência**: por exemplo, cupom válido, cupom inexistente, cupom em branco e cupom com letra maiúscula diferente."

> "**Valor-limite**: por exemplo, 10% de 25 centavos dá 2,5 centavos, que tem que arredondar pra 3. E frete igual a zero, que muda a regra do imposto."

> "**Tabela de decisão**, pra saber onde o imposto é cobrado. E **caminho de exceção**, como carrinho que não existe."

> "Seguindo a pirâmide de testes: 36 unitários, que são rápidos e usam Mockito; 8 de integração, com o Spring e o banco de verdade; e 8 de sistema, que chamam a API HTTP do começo ao fim."

### Slide 7, tabela de decisão · Ethan

> "Essa é a tabela de decisão do imposto.
> As condições são: qual endereço a loja usa como base, se ela cobra de cliente de outra província, e se o cliente está na mesma província."

> "Cada coluna virou um caso de teste.
> As regras R1 e R5 passaram.
> Mas as regras R2 e R3 falharam, e a R4 também. Elas revelaram os defeitos D1 e D2, que a Isadora vai mostrar daqui a pouco."

---

## Bloco 4: Rodando os testes (~3 min)

### Slide 8, demonstração · Eduardo · *(terminal aberto)*

> "Agora eu vou rodar os testes."

Digitar o primeiro comando:
```powershell
.\mvnw.cmd -s ..\settings.xml -pl sm-core test "-Dtest=*Calculat*Test"
```

> "Esses são só os testes unitários. Eles rodam rápido porque não sobem banco nem servidor: as dependências são dublês do Mockito.
> A regra do cupom é a única coisa real aqui: ela roda no Drools de verdade."

Digitar o segundo comando:
```powershell
.\mvnw.cmd -s ..\settings.xml install "-Dtest=Checkout*Test,*Calculat*Test" "-DfailIfNoTests=false" "-DexcludedGroups=defeito"
```

> "Agora todos os testes novos que devem passar, nos três níveis.
> Os de integração sobem o Spring com o banco H2.
> Os de sistema sobem a aplicação inteira numa porta aleatória e chamam a API por HTTP, com login JWT."

> *(quando terminar)* "BUILD SUCCESS. Os 40 testes passaram."

Digitar o terceiro comando:
```powershell
.\mvnw.cmd -s ..\settings.xml install "-Dtest=Checkout*Test,*Calculat*Test" "-DfailIfNoTests=false" "-Dgroups=defeito" "-Dmaven.test.failure.ignore=true"
```

> "Agora os testes com a tag `defeito`. Eles **falham de propósito**: cada um afirma o comportamento certo, e o sistema não cumpre.
> Quando o defeito for corrigido, eles passam e viram teste de regressão."

> *(quando terminar)* "As 12 falhas. Nenhuma é erro do teste ou do ambiente: todas são o sistema calculando errado."

*(opcional: rodar a mesma coisa pelo IntelliJ, que mostra a barra verde e vermelha)*

### Slide 9, resultados · Eduardo

> "No total: 52 casos novos, 40 passaram e 12 falharam.
> Essas 12 falhas apontam 7 defeitos diferentes no sistema."

---

## Bloco 5: Defeitos e fim (~2 min)

### Slide 10, os defeitos · Isadora · *(Eduardo mostra o código no IntelliJ)*

> "Vou mostrar os dois defeitos mais graves no código."

O Eduardo abre `TaxServiceImpl.java`, linha 119:

> "O **D1**: aqui o código compara uma String com um enum.
> `taxBasisCalculation.name()` é uma String, e `TaxBasisCalculation.SHIPPINGADDRESS` é um enum. Os dois nunca são iguais, então isso dá sempre falso.
> Resultado: o imposto é sempre calculado pelo endereço de cobrança, mesmo que a loja configure o de entrega ou o da loja."

O Eduardo abre `PromoCoupon.drl`:

> "O **D5**: essa é a única regra de cupom do sistema. Ela só vale até 31 de outubro de 2025, e a data está fixa no código.
> Essa data já passou, então hoje **nenhum cupom funciona**.
> E a data vem do relógio do sistema, sem como trocar no teste. Então nem dá pra testar a regra de um jeito estável."

> "Os outros, rapidinho:
> **D2**: quando a loja salva a configuração de imposto, duas opções se perdem.
> **D3**: o imposto de itens com o mesmo código é somado numa variável, mas a soma nunca é guardada. O cliente paga menos imposto do que devia.
> **D4**: a busca de alíquota ignora a classe fiscal do produto.
> **D6**: o resumo do pedido ignora o cupom do carrinho.
> **D7**: aplicar cupom num carrinho que não existe dá erro 400 em vez de 404."

### Slide 11, encerramento · todos

> **Eduardo:** "Resumindo: os testes originais rodavam o código, mas não protegiam a regra de negócio."

> **Arthur:** "Com as técnicas da disciplina, a gente cobriu a jornada nos três níveis."

> **Ethan:** "E achamos 7 defeitos em partes que nenhum teste original exercitava."

> **Isadora:** "O código está no fork e tudo está no relatório. Obrigada!"

---

## Perguntas que o professor pode fazer

Os quatro precisam saber responder **com as próprias palavras**.

**"Por que essa jornada e não outra?"**
Porque é a que tem mais regra de negócio (imposto, cupom, frete) e nenhum teste do projeto cobre, já que os de pedido estão com `@Ignore`.

**"Qual a diferença entre os três níveis?"**
Unitário: uma classe sozinha, o resto é dublê do Mockito. Integração: várias classes de verdade com o banco H2. Sistema: a aplicação inteira, chamada pela API HTTP.

**"Por que tem teste que falha? Não era pra passar?"**
O teste afirma o que o sistema **deveria** fazer. Se falha, o sistema está errado, não o teste. Eles têm a tag `defeito` pra separar, e quando o defeito for corrigido viram teste de regressão.

**"O que é partição de equivalência? Dá um exemplo."**
Dividir as entradas em grupos que o sistema trata igual e testar um de cada. Exemplo: cupom válido, inexistente, em branco e com letra diferente.

**"E valor-limite?"**
Testar bem na fronteira, onde o erro costuma estar. Exemplo: 0,025 tem que arredondar pra 0,03; frete igual a zero.

**"Como a tabela de decisão virou teste?"**
Cada coluna é uma combinação de condições com a ação esperada. Cada coluna virou um caso de teste.

**"Por que o D1 acontece?"**
`name()` devolve uma String, e ela é comparada com o enum usando `equals`. String e enum nunca são iguais, então dá sempre falso.

**"Por que vocês não corrigiram os defeitos?"**
O trabalho pede pra testar e relatar. Os testes ficam prontos pra mostrar que a correção funcionou.

**"Qual o problema dos testes originais com `@Order`?"**
Eles dependem um do outro. Se rodar um sozinho ou em outra ordem, quebra. Teste bom é independente.

---

## Checklist antes de gravar

- [ ] Os quatro falam o próprio nome no começo
- [ ] Os quatro falam no vídeo
- [ ] JDK 11 ativo e os testes já rodados uma vez antes
- [ ] O vídeo mostra os testes rodando (é obrigatório)
- [ ] `slides.html` em tela cheia (F)
- [ ] `TaxServiceImpl.java` e `PromoCoupon.drl` abertos no IntelliJ
- [ ] Cada um consegue explicar a parte dos outros
- [ ] Vídeo no YouTube como não listado
- [ ] Link do vídeo na linha 7 do `RELATORIO.md`
- [ ] Entrega no Moodle até 01/12, com relatório, link do vídeo e link do fork

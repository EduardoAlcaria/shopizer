# Trabalho 3 — Verificação e Validação de Software

**Grupo:** Eduardo Alcaria Lopes, Arthur Pimentel, Ethan Soares, Isadora Spode Cardoso
**Sistema sob teste:** Shopizer (e-commerce Java)
**Repositório original:** https://github.com/shopizer-ecommerce/shopizer
**Fork com os novos testes:** https://github.com/EduardoAlcaria/shopizer (branch `3.2.7`)
**Vídeo de execução dos testes:** https://www.youtube.com/watch?v=MsUsu0VnJZg

---

## 1. Introdução

### 1.1 Sistema sob análise

O Shopizer é uma plataforma de comércio eletrônico *open source* escrita em Java. Ela oferece catálogo de produtos, carrinho de compras, cálculo de pedido (subtotal, descontos, frete, taxa de manuseio e impostos), clientes, pedidos, pagamentos e uma API REST usada pelas lojas *headless*. Tem regras de negócio não triviais, como regras fiscais por país, província e classe fiscal, impostos compostos (*piggyback*), cupons promocionais processados por regras Drools e cálculo de frete.

O projeto é um build Maven multi-módulo:

| Módulo | Conteúdo |
|---|---|
| `sm-core-model` | Entidades JPA (produto, pedido, imposto, carrinho…) |
| `sm-core-modules` | Interfaces de módulos plugáveis (frete, pagamento, totais) |
| `sm-core` | Serviços de negócio (pedido, imposto, carrinho, preço, Drools) |
| `sm-shop-model` | DTOs da API REST |
| `sm-shop` | Aplicação Spring Boot, controllers REST e *facades* |

Tecnologias: Java 11, Spring Boot 2.5.12, Spring Data JPA/Hibernate, H2 (testes), Drools 7.32 e Maven 3.5 (*wrapper*).

### 1.2 Frameworks e APIs de teste

| Ferramenta | Uso |
|---|---|
| JUnit 4 (via `junit-vintage-engine`) | Testes antigos do `sm-core` |
| JUnit 5 (Jupiter) | Testes da API no `sm-shop` e todos os testes novos |
| Spring Boot Test (`@SpringBootTest`, `SpringExtension`, `TestRestTemplate`) | Contexto Spring nos testes de integração e de sistema |
| Mockito 3 (`mockito-junit-jupiter`) | Dublês nos testes unitários novos |
| AssertJ / Hamcrest | Asserções |
| H2 em memória | Banco dos testes de integração e de sistema |

### 1.3 Como compilar e rodar os testes

Pré-requisito: **JDK 11** (o projeto não compila com versões mais novas do JDK por causa do Maven 3.5.2 do *wrapper*).

```bash
git clone https://github.com/EduardoAlcaria/shopizer.git
cd shopizer
git checkout 3.2.7
```

> **Observação de ambiente:** o `pom.xml` aponta para `repo.spring.io/libs-release`, que hoje exige autenticação. Cada dependência espera um *timeout* nesse repositório antes de cair no Maven Central, e o build fica muito lento. Para evitar isso, use um `settings.xml` que espelhe todos os repositórios no Central:
>
> ```xml
> <settings><mirrors><mirror>
>   <id>central-all</id>
>   <mirrorOf>*,!central</mirrorOf>
>   <url>https://repo.maven.apache.org/maven2</url>
> </mirror></mirrors></settings>
> ```
>
> e passe `-s caminho/settings.xml` nos comandos abaixo.

| Objetivo | Comando |
|---|---|
| Build completo com todos os testes (originais e novos), sem parar nas falhas | `./mvnw install -Dmaven.test.failure.ignore=true` |
| Somente os testes novos que **devem passar** (build verde) | `./mvnw install -Dtest='Checkout*Test,*Calculat*Test' -DfailIfNoTests=false -DexcludedGroups=defeito` |
| Somente os testes que **revelam defeitos** (todos falham) | `./mvnw install -Dtest='Checkout*Test,*Calculat*Test' -DfailIfNoTests=false -Dgroups=defeito -Dmaven.test.failure.ignore=true` |
| Apenas os testes unitários novos | `./mvnw -pl sm-core test -Dtest='*Calculat*Test'` |

Os relatórios ficam em `sm-core/target/surefire-reports` e `sm-shop/target/surefire-reports`.

Os testes que comprovam defeitos têm a *tag* JUnit 5 `defeito`. Eles **falham de propósito** enquanto o defeito existir e passam a funcionar como testes de regressão depois da correção.

---

## 2. Análise crítica dos testes existentes

### 2.1 Inventário

Resultado da execução dos testes originais (antes de qualquer alteração do grupo):

| Módulo | Casos reportados | Executados e aprovados | Ignorados (`@Ignore`/`@Disabled`) | Falhas |
|---|---|---|---|---|
| `sm-core` | 28 | 15 | 13 | 0 |
| `sm-shop` | 33 | 25 | 8 | 0 |
| **Total** | **61** | **40** | **21 (34%)** | **0** |

Classificação por nível:

| Nível | Onde aparece | Observação |
|---|---|---|
| Unitário | Só `DataUtilsTest` (9 casos) e `GeneratePasswordTest` | Único arquivo que usa Mockito é `DataUtilsTest` |
| Integração (serviço + banco) | `sm-core`: `ProductTest`, `CategoryTest`, `ShoppingCartTest`, `ManufacturerTest`, `ProductNextGenTest`, `ModulesTest` | Todos sobem o contexto Spring inteiro com H2 |
| Sistema / API | `sm-shop/.../integration/*` | `@SpringBootTest(RANDOM_PORT)` + `TestRestTemplate` |
| Aceitação / UI | Inexistente | — |

### 2.2 Pontos positivos

- A camada de API tem testes de ponta a ponta reais (servidor HTTP, autenticação JWT, banco H2) para carrinho, categorias, produtos, lojas e usuários.
- Existe uma classe de apoio (`ServicesTestSupport`) que centraliza login e criação de dados (*test fixtures*).
- O banco H2 em memória dá isolamento do ambiente e torna o build reprodutível.

### 2.3 Problemas encontrados

1. **Um terço dos testes está desligado.** 21 de 61 casos têm `@Ignore`/`@Disabled`. Entre eles estão justamente os de maior valor de negócio: `OrderTest`, `InvoiceTest`, `OrderApiIntegrationTest`, `ShippingQuoteByWeightTest`, `ShippingMethodDecisionTest` e `ShippingDistanceProcessorTest`. Na prática, **pedido, frete, impostos e cupons não têm nenhum teste executado.**
2. **Quase não há testes unitários.** Os testes do `sm-core` levantam todo o contexto Spring e o banco para validar regras que poderiam ser isoladas. O resultado é feedback lento (cada classe leva dezenas de segundos) e, quando um teste falha, é difícil localizar o defeito.
3. **Asserções fracas.** A maioria verifica apenas `assertNotNull` ou o código HTTP (`201`, `200`). Exemplo: `ShoppingCartAPIIntegrationTest` confere a quantidade de itens, mas nunca confere preço, subtotal ou total. `ProductTest` tem 681 linhas e 3 asserções. São testes que executam o código, mas detectam poucos defeitos (baixo poder de oráculo).
4. **"Eager tests" e métodos gigantes.** `ProductTest`, `OrderTest` e `ShoppingCartTest` concentram dezenas de passos num único `@Test`. Quando falham, não indicam qual regra quebrou.
5. **Dependência de ordem e estado compartilhado.** `ShoppingCartAPIIntegrationTest` usa `@Order` e um objeto `static` (`CartTestBean`) compartilhado entre os casos. Rodar um caso isolado ou em outra ordem quebra os demais.
6. **Nenhuma técnica de projeto de casos aparente.** Não há partição de equivalência, valor-limite nem tabela de decisão. Os dados são sempre o "caminho feliz", com um único valor.
7. **Cobertura não medida.** O `pom.xml` define `coverage.lines=.30` e `coverage.branches=.37`, mas o plugin JaCoCo não está configurado. As metas não são verificadas em lugar nenhum.
8. **Testes ligados ao ambiente.** Alguns testes ignorados dependem de serviços externos (e-mail, Elasticsearch, Google Maps), o que provavelmente motivou o `@Ignore` em vez do uso de dublês.

**Conclusão:** a suíte original serve como *smoke test* da API, mas não protege as regras de negócio centrais do e-commerce. Isso se confirmou na prática: os testes novos encontraram **7 defeitos** em funcionalidades que nenhum teste original exercitava.

---

## 3. Objetivos — jornada de usuário selecionada

### 3.1 Jornada: "Fechar a conta do carrinho com cupom, frete e impostos"

> **Como** cliente de uma loja Shopizer,
> **quero** montar meu carrinho, aplicar um cupom de desconto e ver o total do pedido com frete e impostos,
> **para** saber exatamente quanto vou pagar antes de finalizar a compra.

**Fluxo principal**
1. O cliente adiciona um ou mais produtos (com quantidades) ao carrinho.
2. O sistema calcula o subtotal (preço × quantidade de cada item).
3. O cliente aplica um código de cupom.
4. O sistema valida o cupom e, se for válido, abate o desconto do subtotal.
5. O sistema soma frete e taxa de manuseio (quando houver).
6. O sistema calcula os impostos conforme o endereço do cliente, a configuração fiscal da loja e a classe fiscal de cada produto.
7. O sistema apresenta o resumo do pedido (subtotal, desconto, frete, manuseio, impostos e total).

**Fluxos alternativos e de exceção**
- A1: cupom inexistente ou em branco não altera o total.
- A2: frete grátis zera a linha de frete.
- A3: a loja sem taxa de manuseio configurada ignora o manuseio.
- A4: cliente de outra província ou estado: a cobrança depende da configuração da loja.
- E1: carrinho inexistente retorna 404.

**Critérios de aceitação**
- CA1: subtotal = Σ (preço × quantidade).
- CA2: cupom válido concede o percentual da regra sobre (preço × quantidade) de cada item.
- CA3: total = subtotal − descontos + frete + manuseio + impostos.
- CA4: o imposto usa a base configurada (endereço de entrega, de cobrança ou da loja) e a classe fiscal do produto.
- CA5: impostos compostos (*piggyback*) incidem sobre o valor já tributado.
- CA6: valores arredondados a 2 casas com `HALF_UP`.
- CA7: o resumo do pedido (`/cart/{code}/total`) é coerente com o carrinho, inclusive com o cupom aplicado.

**Por que esta jornada:** ela envolve as regras de negócio mais ricas do sistema (impostos, Drools, totais) e **não está coberta por nenhum teste existente**, porque os testes de pedido estão todos com `@Ignore`.

### 3.2 Componentes exercitados

| Componente | Classe |
|---|---|
| Cálculo do total do pedido | `OrderServiceImpl.caculateOrderTotal` |
| Impostos | `TaxServiceImpl.calculateTax`, `TaxRateServiceImpl`, `TaxConfiguration` |
| Cupom promocional | `PromoCodeCalculatorModule` + regra `PromoCoupon.drl` (Drools) |
| Variações de total | `OrderTotalServiceImpl` |
| API REST | `ShoppingCartApi` (`/cart`, `/cart/{code}/promo/{promo}`), `OrderTotalApi` (`/cart/{code}/total`) |

---

## 4. Casos de teste

Técnicas aplicadas: **partição em classes de equivalência (PCE)**, **análise de valor-limite (AVL)**, **tabela de decisão (TD)** e **teste de caminho de exceção**. Os níveis seguem a pirâmide de testes: muitos unitários (rápidos, com dublês), alguns de integração (serviços reais + banco H2) e poucos de sistema (API HTTP de ponta a ponta).

### 4.1 Classes de equivalência

| Variável | Classes válidas | Classes inválidas / especiais |
|---|---|---|
| Cliente | identificado (V1) | nulo (I1) |
| Endereço fiscal | com zona (V2); só estado em texto (V3) | sem zona e sem estado (I2) |
| Alíquotas | uma (V4); várias combinadas (V5); compostas (V6) | nenhuma cadastrada (I3) |
| Frete | pago (V7); grátis (V8); ausente (V9) | manuseio sem frete (I4) |
| Taxa de manuseio da loja | > 0 (V10) | = 0 (I5) |
| Cupom | válido `Test1234` (V11) | inexistente (I6); em branco (I7); caixa diferente (I8) |
| Carrinho | existente (V12) | inexistente (I9) |
| Resumo do pedido | não nulo (V13) | nulo (I10) |

### 4.2 Valor-limite

| Limite | Caso |
|---|---|
| Arredondamento de centavos: 0,25 × 10% = 0,025, que vira 0,03 (`HALF_UP`) | CT-U08 |
| Frete = 0 (fronteira para incluir manuseio na base do imposto) | CT-U05 |
| Taxa de manuseio = 0 (fronteira da regra) | CT-U21 |
| Quantidade 1 vs. N (linearidade do subtotal) | CT-U15, CT-U16, CT-S01 |

### 4.3 Tabela de decisão — onde o imposto é cobrado

| Regra | R1 | R2 | R3 | R4 | R5 |
|---|---|---|---|---|---|
| Base de cálculo | cobrança | entrega | loja | cobrança | cobrança |
| Cobrar de outra província? | S | S | S | N | S |
| Cliente na mesma província da loja? | S | — | — | N | N |
| **Ação: endereço usado** | cobrança | entrega | loja | — | cobrança |
| **Ação: cobra imposto?** | sim | sim | sim | **não** | sim |
| Caso de teste | CT-U03, CT-I02 | CT-U12 | CT-U13 | CT-U10, CT-I04 | CT-I03 |

### 4.4 Casos implementados

Legenda: ✅ passou · ❌ falhou, revelando um defeito (tag `defeito`)

#### Unitários — `sm-core/src/test/java/com/salesmanager/test/checkout/unit`

| ID | Classe | Descrição | Técnica | Resultado |
|---|---|---|---|---|
| CT-U01 | TaxServiceCalculationTest | Cliente nulo não gera imposto | PCE I1 | ✅ |
| CT-U02 | TaxServiceCalculationTest | Endereço sem zona e sem estado não gera imposto | PCE I2 | ✅ |
| CT-U03 | TaxServiceCalculationTest | Alíquota única sobre preço × quantidade | PCE V4 | ✅ |
| CT-U04 | TaxServiceCalculationTest | Frete e manuseio entram na base da classe padrão | PCE V7 | ✅ |
| CT-U05 | TaxServiceCalculationTest | Manuseio sem frete não entra na base | AVL / PCE I4 | ✅ |
| CT-U06 | TaxServiceCalculationTest | Alíquotas combinadas usam a mesma base | PCE V5 | ✅ |
| CT-U07 | TaxServiceCalculationTest | Alíquota composta (*piggyback*) incide sobre valor tributado | PCE V6 | ✅ |
| CT-U08 | TaxServiceCalculationTest | Arredondamento `HALF_UP` em centavos | AVL | ✅ |
| CT-U09 | TaxServiceCalculationTest | Sem alíquota cadastrada não gera imposto | PCE I3 | ✅ |
| CT-U10 | TaxServiceCalculationTest | Não cobra imposto de outra província quando configurado | TD R4 | ✅ |
| CT-U11 | TaxServiceCalculationTest | Estado em texto usa busca por estado | PCE V3 | ✅ |
| CT-U12 | TaxServiceCalculationTest | Base `SHIPPINGADDRESS` usa endereço de entrega | TD R2 | ❌ D1 |
| CT-U13 | TaxServiceCalculationTest | Base `STOREADDRESS` usa endereço da loja | TD R3 | ❌ D1 |
| CT-U14 | TaxServiceCalculationTest | Imposto de mesmo código em classes diferentes é somado | PCE | ❌ D3 |
| CT-U34 | TaxServiceCalculationTest | Serialização da configuração preserva as regras de cobrança | PCE | ❌ D2 |
| CT-U15 | OrderTotalCalculationTest | Subtotal = Σ preço × quantidade | CA1 | ✅ |
| CT-U16 | OrderTotalCalculationTest | Subtotal registrado no item | AVL | ✅ |
| CT-U17 | OrderTotalCalculationTest | Desconto abatido do subtotal (parametrizado: `SHOPPINGCART`, `ORDERTOTAL`) | PCE | ✅ ✅ |
| CT-U18 | OrderTotalCalculationTest | Frete pago somado ao total | PCE V7 | ✅ |
| CT-U19 | OrderTotalCalculationTest | Frete grátis zera a linha de frete | PCE V8 | ✅ |
| CT-U20 | OrderTotalCalculationTest | Manuseio cobrado quando a loja tem taxa | TD / PCE V10 | ✅ |
| CT-U21 | OrderTotalCalculationTest | Manuseio ignorado quando a loja não tem taxa | AVL / PCE I5 | ✅ |
| CT-U22 | OrderTotalCalculationTest | Impostos somados ao total e ao total de impostos | CA3 | ✅ |
| CT-U23 | OrderTotalCalculationTest | Jornada completa: itens, cupom, frete, manuseio e imposto | CA3 | ✅ |
| CT-U24 | OrderTotalCalculationTest | Linhas do resumo em ordem de exibição | — | ✅ |
| CT-U25 | OrderTotalCalculationTest | Sem frete não consulta configuração de frete | PCE V9 | ✅ |
| CT-U26 | OrderTotalCalculationTest | Resumo nulo é rejeitado | PCE I10 | ✅ |
| CT-U27 | OrderTotalCalculationTest | Cliente nulo é rejeitado | PCE I1 | ✅ |
| CT-U28 | PromoCodeCalculatorTest | Cupom em branco não gera desconto (parametrizado: `""`, `"   "`) | PCE I7 | ✅ ✅ |
| CT-U29 | PromoCodeCalculatorTest | Cupom inexistente não gera desconto | PCE I6 | ✅ |
| CT-U30 | PromoCodeCalculatorTest | Cupom com caixa diferente não é reconhecido | PCE I8 | ✅ |
| CT-U31 | PromoCodeCalculatorTest | Resumo nulo é rejeitado | PCE I10 | ✅ |
| CT-U32 | PromoCodeCalculatorTest | Loja nula é rejeitada | PCE | ✅ |
| CT-U33 | PromoCodeCalculatorTest | Cupom válido concede 10% sobre preço × quantidade | PCE V11 / CA2 | ❌ D5 |

Dublês usados: `TaxRateService`, `TaxClassService`, `MerchantConfigurationService`, `OrderTotalService`, `ShippingService`, `TaxService` e `PricingService` (Mockito). No CT-U28 a CT-U33 a regra Drools é **real**: só o preço é simulado.

#### Integração — `sm-core/src/test/java/com/salesmanager/test/checkout/integration`

Contexto Spring real, repositórios JPA e banco H2. Cada teste roda em transação revertida ao final (`@Transactional`). Dados: loja padrão em Quebec (CA), GST 5% nacional e QST 10% em Quebec.

| ID | Descrição | Técnica | Resultado |
|---|---|---|---|
| CT-I01 | Configuração de imposto é persistida e recuperada | PCE | ❌ D2 |
| CT-I02 | Cliente na província da loja paga imposto federal e provincial | TD R1 | ✅ |
| CT-I03 | Cliente em outra província paga só o imposto nacional | TD R5 | ✅ |
| CT-I04 | Cliente em outra província isento quando a loja desativa a cobrança | TD R4 | ❌ D2 |
| CT-I05 | Total do pedido combina itens, frete e impostos | CA3 | ✅ |
| CT-I06 | Cupom em branco não altera o total | PCE I7 | ✅ |
| CT-I07 | Busca de alíquotas respeita a classe fiscal do produto | CA4 | ❌ D4 |
| CT-I08 | Cupom válido reduz o subtotal do pedido | CA2 | ❌ D5 |

#### Sistema — `sm-shop/src/test/java/com/salesmanager/test/shop/system/checkout`

Aplicação completa em porta aleatória, chamadas HTTP com `TestRestTemplate` e autenticação JWT. Cada caso cria o próprio carrinho, sem dependência de ordem.

| ID | Descrição | Técnica | Resultado |
|---|---|---|---|
| CT-S01 | Carrinho totaliza preço × quantidade | CA1 / AVL | ✅ |
| CT-S02 | Segundo produto acumula no subtotal | CA1 | ✅ |
| CT-S03 | Resumo do pedido coerente com o carrinho | CA7 | ✅ |
| CT-S04 | Cupom inexistente não altera o total | PCE I6 | ✅ |
| CT-S05 | Resumo de carrinho inexistente retorna 404 | PCE I9 | ✅ |
| CT-S06 | Cupom em carrinho inexistente retorna 404 | PCE I9 | ❌ D7 |
| CT-S07 | Cupom válido concede 10% de desconto no carrinho | CA2 | ❌ D5 |
| CT-S08 | Resumo do pedido considera o cupom do carrinho | CA7 | ❌ D5/D6 |

---

## 5. Resultado dos testes

### 5.1 Resumo

| Nível | Casos executados | Passaram | Falharam (defeito) |
|---|---|---|---|
| Unitário | 36 | 31 | 5 |
| Integração | 8 | 4 | 4 |
| Sistema | 8 | 5 | 3 |
| **Total** | **52** | **40** | **12** |

Todas as falhas são **asserções do comportamento esperado** que o sistema não cumpre. Nenhuma falha vem de erro no código de teste ou no ambiente. A execução com `-DexcludedGroups=defeito` termina com `BUILD SUCCESS`. A execução com `-Dgroups=defeito` faz todos os casos de defeito falharem.

### 5.2 Defeitos encontrados

| ID | Defeito | Local | Evidência | Impacto |
|---|---|---|---|---|
| **D1** | A escolha da base de cálculo do imposto compara `String` com `enum` (`taxBasisCalculation.name().equals(TaxBasisCalculation.SHIPPINGADDRESS)`), o que dá sempre `false`. O endereço de entrega e o endereço da loja **nunca** são usados: o imposto sempre sai pelo endereço de cobrança. | `TaxServiceImpl.java:119,126,133` | CT-U12, CT-U13 | Imposto cobrado do estado errado quando entrega ≠ cobrança. Lojas configuradas para tributar pelo endereço da loja não cobram imposto de clientes sem zona. |
| **D2** | `TaxConfiguration.toJSONString()` grava só `taxBasisCalculation`. As flags `collectTaxIfDifferentProvinceOfStoreCountry` e `collectTaxIfDifferentCountryOfStoreCountry` se perdem ao salvar. | `TaxConfiguration.java:22` | CT-U34, CT-I01, CT-I04 | O lojista desativa a cobrança interestadual e o sistema continua cobrando. |
| **D3** | A consolidação de impostos de mesmo código descarta a soma: `amount = amount.add(...)` grava o resultado numa variável local que nunca é devolvida ao `TaxItem`, então só o primeiro item de cada código é mantido. | `TaxServiceImpl.java:277-282` | CT-U14 | Carrinho com produtos de classes fiscais diferentes paga **menos** imposto do que deveria. |
| **D4** | `listByCountryZoneAndTaxClass` ignora o parâmetro `taxClass`: devolve todas as alíquotas da zona. | `TaxRateServiceImpl.java:51-52` | CT-I07 | Produtos isentos ou de classe fiscal própria recebem as alíquotas da classe padrão. Hoje o efeito fica parcialmente escondido pelo D3. |
| **D5** | A única regra de cupom (`Test1234`) está fixa no código com validade `date < "31-Oct-2025"`, que já passou. Nenhum cupom funciona. A data também é obtida com `new Date()` dentro do módulo, sem relógio injetável, o que impede testar a regra de forma determinística. | `PromoCoupon.drl:13`, `PromoCodeCalculatorModule` | CT-U33, CT-I08, CT-S07 | Funcionalidade de cupom inoperante. |
| **D6** | O endpoint `GET /cart/{code}/total` monta o `OrderSummary` sem copiar o `promoCode` do carrinho, então o resumo do pedido ignora o cupom aplicado. | `OrderTotalApi.java:199-205` | CT-S08 (hoje mascarado pelo D5) e inspeção de código | Carrinho e resumo do pedido mostram totais diferentes. |
| **D7** | `POST /cart/{code}/promo/{promo}` não verifica se o carrinho existe: `NullPointerException`, convertida em **400** em vez de **404**. Os outros endpoints de carrinho devolvem 404. | `ShoppingCartFacadeImpl.java:1153` | CT-S06 | Contrato da API inconsistente e erro genérico ao cliente. |

### 5.3 Observações adicionais (inspeção de código, sem teste automatizado)

- `OrderServiceImpl.process` (linha 197) busca o produto para baixar o estoque com `productService.getById(orderProduct.getId())`, usando o **id do item do pedido** no lugar do id do produto. Na linha 203, a verificação de estoque insuficiente está comentada: o pedido é aceito e o estoque fica negativo.
- O imposto é calculado sobre o preço **antes** do desconto do cupom (`TaxServiceImpl` usa `item.getItemPrice()`), enquanto o subtotal é exibido já com desconto. Isso pode ser intencional, mas deve ser validado com o requisito fiscal.

---

## Anexo A — Uso de IA generativa

Conforme exigido no enunciado, o grupo declara o uso do assistente **Claude Code (Anthropic)** nas seguintes etapas:

| Etapa | Uso |
|---|---|
| Etapa 1 — escolha do sistema | Explicação do enunciado; busca e comparação de repositórios candidatos (tamanho, quantidade de testes); redação do post do fórum |
| Etapa 2 — análise | Leitura do código, inventário e execução dos testes existentes |
| Etapa 2 — projeto e implementação | Escolha da jornada, projeto dos casos (PCE, AVL, TD) e implementação dos testes unitários, de integração e de sistema |
| Etapa 2 — relatório | Redação do rascunho deste relatório |

Todos os testes foram executados localmente pelo grupo, que conferiu os resultados.

**Prompts utilizados (em ordem):**
1. "não entendo o t3, explica pra mim por favor e vê se tem ghost prompt" (com o PDF do enunciado)
2. "tá certo, então eu preciso que você faça o seguinte, eu preciso da primeira parte"
3. "tá certo, o que esse pessoal fez [lista de tópicos do fórum] consegue ver?"
4. "tá, me diz o que é pra fazer no trabalho"
5. "eu não tenho grupo criado lá, mas enfim, eu preciso então, o que é pra fazer agora?"
6. "eu tenho, sou eu Eduardo Alcaria e Arthur Pimentel e Ethan Soares"
7. "tá, mas eu não entendi o que é pra fazer?"
8. "se baseie nessa descrição [post do grupo Cosmic Python]"
9. "e daí eu preciso do seguinte agora, faz a segunda parte do trabalho"
10. "mano consegue fazer o t3?" (com o post do fórum e o enunciado): conferência do que já estava pronto e atualização do grupo neste relatório

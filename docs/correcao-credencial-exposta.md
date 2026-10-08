---
title: Correção da credencial exposta no sso-client-requester
description: Três achados de segurança no sso-client-requester — senha padrão no código publicado, senha no log e corpo JSON montado por concatenação — e a correção sugerida, em ordem.
tipo: explicacao
publico: desenvolvedor
atualizado: 2026-09-28
---

# Correção da credencial exposta no sso-client-requester

> **Documento temporário.** Válido até a senha ser trocada e uma versão corrigida da biblioteca ser publicada. Depois disso, o registro fica na entrada `Segurança` do `CHANGELOG.md` e este arquivo é apagado.

Este documento descreve três problemas de segurança encontrados no `sso-client-requester` em 2026-09-28 e sugere como corrigi-los.
É para quem vai fazer a correção, numa sessão própria; tudo o que está aqui foi verificado no código, no histórico do git e nos artefatos publicados, exceto o que está marcado como não verificado.

**A senha não aparece neste documento, e não deve aparecer em nenhum commit, log ou texto da correção.**
Para localizá-la, abra o arquivo citado.

## Achado 1 — senha padrão no código publicado

### O que é

`src/main/java/com/sysnormal/security/auth/sso/sso_client_requester/properties/SsoProperties.java` declara valores padrão reais para a conta de serviço:

| Campo | Chave de configuração | Padrão no código |
|---|---|---|
| `defaultEmail` | `sso.default-email` | Um e-mail real da empresa |
| `defaultPassword` | `sso.default-password` | **Uma senha real, em texto** |
| `defaultDomainId` | `sso.default-domain-id` | `1` |
| `baseEndpoint` | `sso.base-endpoint` | `http://localhost:3001` |

Quando o consumidor não configura `sso.default-email` e `sso.default-password`, o `SsoClientRequesterService` faz login com esses padrões (`loginOnSso()`, linhas 195 e 201; `getToken()`, linha 119).

### Onde está exposta

| Onde | Desde | Verificado |
|---|---|---|
| Repositório `sysnormal1/sso-client-requester` no GitHub, **público** | Commit `6ed98fb`, 2026-02-11 — presente em `main`, `dev` e `feature/systems-to-domains` | A API do GitHub responde 200 sem autenticação |
| **Maven Central**, versões `0.0.1`, `0.0.2` e `0.0.3` | Cada publicação | A senha está compilada no `SsoProperties.class` dos três jars |
| Outros arquivos do workspace | — | Nenhum: a busca em `SYSNORMAL` e `OIIS` (código e configuração) só acha o `SsoProperties.java` |

O Maven Central é **imutável**: versão publicada não se apaga.
Tirar a senha do código impede a próxima exposição, mas não desfaz as que já aconteceram.
**A correção de fato é trocar a senha.**

### Quem depende do padrão

Nenhum consumidor conhecido.
Os quatro serviços que declaram a biblioteca, direto ou pelo `sso-client-service-requester`, configuram e-mail e senha no próprio `config/application.yml`:

- `server-service`
- `reports/report-service`
- `integrations/winthor-integration-service`
- `data/public-registry-service`

Não verificado: ambientes de produção e homologação, cujos arquivos de configuração não estão nesta máquina.

## Achado 2 — senha e refresh token no log

`SsoClientRequesterService.java` registra o corpo da requisição em nível DEBUG:

- linha 174, em `loginOnSso`: o corpo tem **e-mail e senha**;
- linha 209, em `refreshTokenOnSso`: o corpo tem o **refresh token**.

Com DEBUG ligado para o pacote, a senha vai para o arquivo de log de cada serviço consumidor.

Verificado: os logs locais dos quatro consumidores não têm nenhuma linha com esse corpo.
Não verificado: os logs de produção.

## Achado 3 — corpo JSON montado por concatenação

As mesmas linhas montam o JSON colando texto:

```java
String bodyValue = "{" + (domainId != null ? "\"domainId\":"+domainId+"," : "") + "\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
```

Senha com `"` ou `\` gera JSON inválido, e o login falha sem dizer por quê.
E-mail ou senha com `","campo":"valor` acrescenta campos ao corpo.
É o menos grave dos três, mas a correção é a mesma do achado 2, então vale fazer junto.

## Correção sugerida

Na ordem: primeiro o que fecha a exposição, depois o código.

### 1. Trocar a senha da conta de serviço

Ação de quem administra o SSO, antes de qualquer commit.
Depois, atualizar `sso.default-password` no `config/application.yml` dos quatro consumidores e nos ambientes de produção e homologação.

Reescrever o histórico do git não resolve: o Central e qualquer clone já têm o valor.
Com a senha trocada, o valor exposto deixa de valer.

### 2. Tirar os padrões de credencial do código

Em `SsoProperties.java`, sem valor padrão para `defaultEmail` e `defaultPassword`:

```java
private String defaultEmail;
private String defaultPassword;
```

No `SsoClientRequesterService`, os métodos que usam os padrões falham com mensagem que diz o que configurar, em vez de mandar credencial nula ao SSO:

```java
private void requireDefaultCredentials() {
    if (!StringUtils.hasText(ssoProperties.getDefaultEmail()) || !StringUtils.hasText(ssoProperties.getDefaultPassword())) {
        throw new IllegalStateException("configure sso.default-email e sso.default-password para usar o login da conta de serviço");
    }
}
```

`baseEndpoint` com `localhost:3001` não é segredo, mas aponta para uma porta onde o SSO não roda (o local é 3000); vale decidir se fica sem padrão também.

### 3. Montar o corpo como objeto e parar de logar

Trocar a string por um `Map`, que o `WebClient` serializa escapando tudo, e remover os dois `logger.debug("bodyValue {}", ...)`:

```java
Map<String, Object> body = new LinkedHashMap<>();
if (domainId != null) body.put("domainId", domainId);
body.put("email", email);
body.put("password", password);
// ...
        .bodyValue(body)
```

O mesmo em `refreshTokenOnSso`, com `Map.of("refreshToken", refreshToken)`.
Se for útil manter algum log, registre só o e-mail e o `domainId`.

### 4. Publicar a versão corrigida

É biblioteca publicada, então vale a seção 10 das [convenções de documentação](../../../../../docs/CONVENCOES.md):

- versão nova no Central (a última publicada é `0.0.3`; os serviços consomem `0.0.5-SNAPSHOT` local);
- `CHANGELOG.md`, que ainda não existe no repositório, com a entrada em `Segurança`, descrevendo o efeito para quem consome: "os padrões de `sso.default-email` e `sso.default-password` deixam de existir; configure os dois";
- atualizar a versão nos quatro consumidores.

## Verificação

- O login da conta de serviço funciona em cada um dos quatro consumidores, com a senha nova.
- A senha antiga é recusada pelo SSO.
- A busca pelo valor antigo no código da biblioteca não acha nada — faça a busca lendo o valor de um arquivo local, sem digitá-lo no comando.
- Os testes da biblioteca cobrem: sem configuração, `loginOnSso()` falha com a mensagem acima; senha com `"` e `\` chega ao SSO intacta.

# Orbbit

## Requisitos

- Java 25 (LTS)
- Node.js e npm
- Docker Desktop com Docker Compose

## Rodar localmente

1. Inicie o PostgreSQL e o relay TURN local usado pelas chamadas:

   ```powershell
   docker compose up -d db turn
   ```

2. Em outro terminal, inicie o backend:

   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:run
   ```

   O Java ativo precisa ser o JDK 25. O backend aplica as migrações do Flyway ao iniciar e valida o schema com Hibernate.

3. Em outro terminal, inicie o frontend:

   ```powershell
   cd frontend
   npm ci
   npm run dev -- --host 127.0.0.1
   ```

   Abra http://127.0.0.1:8000. A saúde do backend e do banco fica disponível em http://localhost:8080/actuator/health.

O Compose usa credenciais locais de desenvolvimento (`orbbit`/`orbbit`) e persiste os dados no volume `orbbit-postgres-data`. `docker compose down` para o banco sem apagar o volume; `docker compose down -v` também apaga os dados locais.

Em desenvolvimento, o frontend usa o relay local em `127.0.0.1:3478` por TCP, pois o TURN por UDP não é acessível neste ambiente Windows/Brave. Em produção, configure `VITE_TURN_URL`, `VITE_TURN_USERNAME` e `VITE_TURN_CREDENTIAL` para um relay alcançável; não reutilize as credenciais locais.

O banco guarda a presença atual dos avatares. Eles são removidos ao desconectar e a tabela é limpa quando o backend inicia para evitar avatares órfãos após uma queda. O cadastro de contas e perfis públicos também fica no PostgreSQL; o histórico de movimentos não é salvo.

## Contas e perfis

Visitantes ainda podem entrar nas salas sem cadastro. Para manter um perfil público em `/{username}` e exibir a identidade da conta nas salas, use **Sign up** no topo da página. O cadastro pede username, nome de exibição e senha; não exige e-mail. Usernames são únicos e não podem usar nomes reservados do app. As senhas são armazenadas com hash BCrypt e o login usa sessão HTTP com proteção CSRF.

É possível editar o nome de exibição e a bio na própria página de perfil. O username é permanente por enquanto. Amizades, mensagens privadas e histórico de chat ainda não fazem parte deste marco.

## Salas, mesas e chat ao vivo

O catálogo inicial de salas temáticas e mesas é inserido pela migração `V2__add_room_catalog_and_tables.sql`. O frontend lista o catálogo por `GET /api/rooms`. Ao entrar em uma sala, clicar no mapa move o avatar; clicar em uma mesa move o avatar até ela e abre o chat.

Ao entrar em uma sala, a URL passa a ser `/{roomId}`; ao abrir uma mesa, `/{roomId}/{tableId}`. Os slugs atuais vêm do catálogo, como `/study-lounge/study-reading`. Voltar, avançar e recarregar mantêm a sala ou mesa aberta. As páginas públicas de perfil continuam em `/{username}`; um slug de sala tem prioridade quando corresponde a uma sala do catálogo.

O WebSocket usa STOMP em `/ws`. Clientes publicam movimento em `/app/rooms/{roomId}/move`, sentam em uma mesa em `/app/rooms/{roomId}/tables/{tableId}/sit` e enviam mensagens em `/app/rooms/{roomId}/tables/{tableId}/messages`. O estado dos avatares é transmitido em `/topic/rooms/{roomId}` e as mensagens ao vivo em `/topic/rooms/{roomId}/tables/{tableId}/messages`. Apenas avatares sentados naquela mesa podem enviar mensagens. As mensagens ficam salvas no PostgreSQL; ao abrir uma mesa, a interface carrega as 100 mais recentes e recebe novas mensagens em tempo real. A tela da mesa reserva o painel principal à esquerda para conteúdo compartilhado e mostra o chat em uma coluna lateral.

## Testes

Com o Docker em execução:

```powershell
cd backend
.\mvnw.cmd test
```

Os testes de repositório iniciam um PostgreSQL descartável usando Testcontainers.

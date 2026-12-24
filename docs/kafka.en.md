# How Kafka works in this project

*[Leer en español](kafka.md)*

Kafka is a log of messages: one program appends them at the end and others read them at their own pace. Unlike a traditional queue, reading a message doesn't delete it.

The names in the code are in Spanish. The [README](../README.en.md) has a short glossary.

## The path of an invoice

```text
POST /facturas
   │  a single PostgreSQL transaction
   ├─> facturas            (RECIBIDA, with its XML)
   └─> avisos_pendientes   (the invoice ID)
              │
              │  PublicadorAvisos, every 500 ms
              v
   Kafka: topic facturas-recibidas, 3 partitions
              │
              │  LectorAvisos, group "validador"
              v
        ValidacionServicio ──> facturas (VALIDA or INVALIDA, no XML) and hallazgos
              │
              │  if it still fails after three retries
              v
   Kafka: topic facturas-recibidas-dlt, and the invoice ends up in ERROR
```

The API responds when the first step is done. The rest happens afterwards.

## Why it is needed

To validate a single invoice, it isn't. It helps when many arrive at once: receiving them is fast, and validating them can take as long as it needs without anyone waiting on an open connection. It also makes it possible to add another application that helps validate, without changing the one that receives.

The cost is that the result is no longer ready when the API responds, and that there are more parts that can fail. The rest of this document is about those failures.

## Kafka terms and where they are

| Concept | What it is | Here |
| --- | --- | --- |
| Topic | The channel where messages are published | `facturas-recibidas`, in [`KafkaConfig`](../src/main/java/dev/crisscott/facturas/mensajeria/KafkaConfig.java) |
| Partition | A part of the topic. Order is only kept within each one | 3 |
| Key | Decides which partition a message goes to. The same key always goes to the same one | The invoice ID |
| Producer | Publishes | [`PublicadorAvisos`](../src/main/java/dev/crisscott/facturas/mensajeria/PublicadorAvisos.java) |
| Consumer | Reads | [`LectorAvisos`](../src/main/java/dev/crisscott/facturas/mensajeria/LectorAvisos.java) |
| Consumer group | Consumers that share the partitions. Each partition is read by only one of them | `validador`, with 3 consumers |
| Dead letter topic | A separate topic for messages that could not be processed | `facturas-recibidas-dlt` |
| Offset | The position of a message in its partition. The group stores how far it has read | Managed by Spring Kafka |

With 3 partitions, a fourth consumer in the same group would have nothing to do: the number of partitions is the maximum number of useful consumers.

## The three problems

### 1. The invoice was stored, but its message never went out

PostgreSQL and Kafka don't share a transaction. If the API stored the invoice and then published, a crash between the two steps would leave an invoice that nobody validates. The other way around, it would leave a message for an invoice that doesn't exist.

**Solution: transactional outbox.** The message is stored in the `avisos_pendientes` table, in the same transaction as the invoice ([`FacturasServicio.recibir`](../src/main/java/dev/crisscott/facturas/factura/FacturasServicio.java)). `PublicadorAvisos` moves them to Kafka later, and deletes them only once Kafka confirms.

That is why the API keeps receiving invoices while Kafka is down: messages pile up in the table and go out when it comes back.

If several applications are publishing, `for update skip locked` makes each one take different messages.

### 2. The same message arrives twice

Kafka delivers each message **at least once**. There are two ways it can be repeated:

- `PublicadorAvisos` publishes, and the application crashes before deleting the pending row.
- `LectorAvisos` validates, and the application crashes before Kafka records that the message was read.

The read could be recorded before validating, but then a crash would lose the message. Repeating is better than losing.

**Solution: idempotency.** Processing twice leaves the same result as processing once. The result is stored with this condition:

```sql
update facturas set estado = ?, xml = null
where folio = ? and estado = 'RECIBIDA'
```

If the invoice already has a result, no row changes and the message is ignored. If two identical messages arrive at the same time, PostgreSQL makes the second one wait; by its turn, the status has already changed.

### 3. A message always fails

Within a partition, messages are read in order. If one fails and is retried without a limit, the ones behind it wait forever.

**Solution: limited retries and a dead letter topic.** After three retries, the message is copied to the `facturas-recibidas-dlt` topic, the invoice ends up in `ERROR` and the partition moves on. This is in `KafkaConfig.manejoDeFallas`.

The retry count lives in the consumer's memory. If the partition moves to another one halfway through, the new one starts from zero: the invoice may be tried a few extra times, but it isn't lost.

The order matters: first the dead letter topic, then the status, and only then is the message marked as read. If something fails halfway, everything is repeated.

**Not every failure is about the invoice.** If PostgreSQL is down, they all fail. With the same limit, a one-minute outage would send invoices with nothing wrong to `ERROR`. So while the database doesn't respond, retries have no limit.

The dead letter topic stores the invoice ID and the exception class. Spring Kafka also adds the message and the stack trace, but they are removed here because they could carry invoice data.

To process the invoices in `ERROR` again, once the cause is fixed:

```sh
scripts/reintentar-errores.sh
```

The script moves them back to `RECIBIDA` and creates their pending message. From there they follow the usual path.

## What the message carries

Only the invoice ID. Kafka keeps messages for a week even after they are read, so the XML would leave tax data stored there. Whoever reads the message looks up the invoice in the database.

## See it work

Start everything and send the example invoices:

```sh
docker compose up --build --wait
scripts/probar-ejemplos.sh
```

**The messages in the topic.** They are still there after being read. Exit with `Ctrl+C`:

```sh
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic facturas-recibidas --from-beginning
```

**The dead letter topic.** With its headers, which say where each message came from and which exception caused it:

```sh
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic facturas-recibidas-dlt --from-beginning \
  --formatter-property print.headers=true
```

**The partitions and how far the group has read.** `LAG` is how many messages are left to read:

```sh
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server localhost:9092 --describe --group validador
```

**A Kafka outage.** Stop it and send an invoice: you get its ID, but it stays in `RECIBIDA`.

```sh
docker compose stop kafka
CLAVE=$(scripts/claves.sh crear mi-tienda)
curl -H "Authorization: Bearer $CLAVE" -H 'Content-Type: application/xml' --data-binary @ejemplos/factura-valida.xml http://localhost:8080/facturas
docker compose exec postgres psql -U facturas -c 'select * from avisos_pendientes'
docker compose start kafka
```

When Kafka comes back, the message goes out and the invoice changes status on its own.

## What the tests cover

[`MensajeriaTest`](../src/test/java/dev/crisscott/facturas/mensajeria/MensajeriaTest.java) uses real PostgreSQL and Kafka. The name of each test says, in Spanish, what it guarantees: a hundred invoices give a hundred results, a repeated message is ignored, an invoice that always fails doesn't stop the others, and invoices are still received while Kafka is down.

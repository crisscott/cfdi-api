# How much it can take

*[Leer en español](rendimiento.md)*

Numbers measured with [`scripts/prueba-de-carga.sh`](../scripts/prueba-de-carga.sh), which sends the valid example invoice many times and waits until they all have a result.

## With and without Kafka

Stage 2 of the project validated each invoice before responding, without Kafka. That version got the same load, 5,000 invoices:

| | With Kafka | Without Kafka |
| --- | --- | --- |
| Response with 20 requests at a time, p50 and p95 | 9 and 25 ms | 16 and 37 ms |
| Response with 100 requests at a time, p50 and p95 | 39 and 122 ms | 50 and 309 ms |
| Time until all 5,000 results were ready, 20 at a time | 6.9 s | 4.5 s |
| Invoices validated per second | 723 | 1,104 |

The p50 is how long half of the requests take, and the p95, how long 95 out of 100 take.

**Kafka doesn't make validation faster: it makes it slower.** Each invoice takes a longer path and goes through the database twice. What improves is the response to whoever sends it, especially when many arrive at once.

With this invoice the difference is small, because validating it takes about 3 ms. If the job were only to validate invoices like this one, the version without Kafka would be better because it is simpler. Kafka is justified by the rest:

- An invoice that was received isn't lost if the application crashes before validating it.
- A spike of invoices piles up and is processed later, instead of saturating the API.
- If validation took longer, whoever sends wouldn't notice.

## How it was measured

- **When:** December 24, 2026.
- **Where:** a virtual machine with 4 cores and 15 GB of memory. Everything ran on it: the API, PostgreSQL, Kafka and the program that sends.
- **How:** with 20 requests at a time, the table shows the third consecutive run of 5,000 invoices. Java is slower right after starting: the first run validated 470 invoices per second. With 100 at a time there was a single run.

## What these numbers don't say

- They are not a guarantee. On another computer they will be different.
- All the invoices are the same and small. One with thousands of line items takes longer.
- The version without Kafka also had no access control or metrics, which have a cost too.
- It wasn't measured with several copies of the application. Today up to three invoices are validated at a time, one per partition.

## Repeat it

```sh
docker compose up --build --wait
scripts/prueba-de-carga.sh 5000       # 20 requests at a time
scripts/prueba-de-carga.sh 5000 100   # 100 requests at a time
```

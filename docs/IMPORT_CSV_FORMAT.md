# Phase 4 CSV import format

Both seeded mappings use RFC 4180 CSV encoded as UTF-8 and require this header
row, in this exact spelling:

```text
externalTransactionId,transactionDate,amount,currency,description,reference
```

`canonical-internal` is selected for `INTERNAL` uploads and
`canonical-external` for `EXTERNAL` uploads. Mapping version 1 is recorded in
the import batch and passed as an identifying Spring Batch job parameter.

Phase 4 validates every data row as follows:

- `externalTransactionId`, `description`, and `reference` are required and
  length-bounded.
- `transactionDate` uses ISO-8601 `yyyy-MM-dd`.
- `amount` is parsed directly as `BigDecimal`, must fit `numeric(19,4)`, and
  cannot require rounding.
- `currency` must be a recognized uppercase ISO-4217 currency code.
- References are trimmed, whitespace-collapsed, and uppercased for matching;
  the original safe source value is retained for later display.

Malformed rows are skipped and recorded only with a row number, safe error
code, and generic message. Raw CSV content is not copied to the error table or
audit log. The two synthetic fixtures under `src/test/resources/fixtures/imports`
contain valid, invalid, and duplicate examples.

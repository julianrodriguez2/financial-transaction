package com.reconforge.batch.importing;

import static org.assertj.core.api.Assertions.assertThat;

import com.reconforge.storage.FileStorage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.batch.item.ExecutionContext;

class CsvTransactionItemReaderTest {

  @Test
  void resumesAtTheFirstUncommittedDataRow() throws Exception {
    FileStorage storage = Mockito.mock(FileStorage.class);
    Mockito.when(storage.open("imports/00000000-0000-0000-0000-000000000001.csv"))
        .thenAnswer(invocation -> csv());
    CsvTransactionItemReader reader =
        new CsvTransactionItemReader(
            storage, "imports/00000000-0000-0000-0000-000000000001.csv", "UTF-8");
    ExecutionContext context = new ExecutionContext();

    reader.open(context);
    assertThat(reader.read().sourceRowNumber()).isEqualTo(2);
    reader.update(context);
    reader.close();

    reader.open(context);
    RawCsvTransaction resumed = reader.read();
    assertThat(resumed.sourceRowNumber()).isEqualTo(3);
    assertThat(resumed.value("externalTransactionId")).isEqualTo("ID-2");
    reader.close();
  }

  private InputStream csv() {
    return new ByteArrayInputStream(
        "externalTransactionId,transactionDate,amount,currency,description,reference\n"
            .concat("ID-1,2026-08-05,10.00,USD,One,REF-1\n")
            .concat("ID-2,2026-08-06,20.00,USD,Two,REF-2\n")
            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }
}

package com.reconforge.batch.importing;

import com.reconforge.storage.FileStorage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.batch.item.ExecutionContext;
import org.springframework.batch.item.ItemStreamException;
import org.springframework.batch.item.ItemStreamReader;

public class CsvTransactionItemReader implements ItemStreamReader<RawCsvTransaction> {

  private static final String NEXT_ROW_KEY = "import.csv.next-data-row";

  private final FileStorage fileStorage;
  private final String storageKey;
  private final Charset charset;
  private InputStream inputStream;
  private Reader reader;
  private CSVParser parser;
  private Iterator<CSVRecord> records;
  private long nextDataRow;

  public CsvTransactionItemReader(FileStorage fileStorage, String storageKey, String charset) {
    this.fileStorage = fileStorage;
    this.storageKey = storageKey;
    this.charset = Charset.forName(charset);
  }

  @Override
  public void open(ExecutionContext executionContext) throws ItemStreamException {
    nextDataRow = executionContext.getLong(NEXT_ROW_KEY, 0L);
    try {
      inputStream = fileStorage.open(storageKey);
      reader = new InputStreamReader(inputStream, charset);
      parser = CSVFormat.RFC4180.builder().setHeader().setSkipHeaderRecord(true).build().parse(reader);
      records = parser.iterator();
      for (long skipped = 0; skipped < nextDataRow && records.hasNext(); skipped++) {
        records.next();
      }
    } catch (IOException | RuntimeException exception) {
      close();
      throw new ItemStreamException("Unable to open staged import CSV.", exception);
    }
  }

  @Override
  public RawCsvTransaction read() {
    if (records == null || !records.hasNext()) {
      return null;
    }
    CSVRecord record = records.next();
    nextDataRow++;
    Map<String, String> values = new LinkedHashMap<>();
    parser
        .getHeaderMap()
        .forEach(
            (header, index) ->
                values.put(header, record.size() > index ? record.get(index) : ""));
    return new RawCsvTransaction(record.getRecordNumber() + 1, Map.copyOf(values));
  }

  @Override
  public void update(ExecutionContext executionContext) {
    executionContext.putLong(NEXT_ROW_KEY, nextDataRow);
  }

  @Override
  public void close() {
    try {
      if (parser != null) {
        parser.close();
      } else if (reader != null) {
        reader.close();
      } else if (inputStream != null) {
        inputStream.close();
      }
    } catch (IOException exception) {
      throw new ItemStreamException("Unable to close staged import CSV.", exception);
    } finally {
      inputStream = null;
      reader = null;
      parser = null;
      records = null;
    }
  }
}

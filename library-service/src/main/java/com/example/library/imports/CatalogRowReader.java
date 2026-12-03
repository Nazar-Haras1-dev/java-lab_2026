package com.example.library.imports;

import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.builder.FlatFileItemReaderBuilder;
import org.springframework.batch.item.file.mapping.BeanWrapperFieldSetMapper;
import org.springframework.batch.item.file.mapping.DefaultLineMapper;
import org.springframework.batch.item.file.transform.DelimitedLineTokenizer;
import org.springframework.core.io.Resource;

public final class CatalogRowReader {

    public static final String[] COLUMNS = {"isbn", "title", "author", "publishedYear", "category", "publisher", "copies"};

    private CatalogRowReader() {
    }

    public static FlatFileItemReader<CatalogRow> create(Resource resource) {
        DelimitedLineTokenizer tokenizer = new DelimitedLineTokenizer();
        tokenizer.setNames(COLUMNS);

        BeanWrapperFieldSetMapper<CatalogRow> fieldSetMapper = new BeanWrapperFieldSetMapper<>();
        fieldSetMapper.setTargetType(CatalogRow.class);

        DefaultLineMapper<CatalogRow> delegate = new DefaultLineMapper<>();
        delegate.setLineTokenizer(tokenizer);
        delegate.setFieldSetMapper(fieldSetMapper);

        return new FlatFileItemReaderBuilder<CatalogRow>()
                .name("catalogReader")
                .resource(resource)
                .encoding("UTF-8")
                .linesToSkip(1)
                .lineMapper((line, lineNumber) -> {
                    CatalogRow row = delegate.mapLine(line, lineNumber);
                    row.setLineNumber(lineNumber);
                    return row;
                })
                .build();
    }
}

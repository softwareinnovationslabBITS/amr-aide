package com.analytical.amr.service;

import com.analytical.amr.taxonomy.TaxonomyStore;
import com.analytical.amr.util.CSVParserUtil;
import com.analytical.amr.util.CsvEntityRowConsumer;
import com.analytical.amr.util.CsvRowFailureConsumer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.File;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AmrCsvIngestionFacade {

    private final TaxonomyStore taxonomy;
    private final CountryService countryService;
    private final StateService stateService;
    private final PathogenService pathogenService;
    private final PhenotypeService phenotypeService;
    private final AgeGroupService ageGroupService;
    private final LuSpecialtyService luSpecialtyService;
    private final LuSourceService luSourceService;
    private final DrugService drugService;
    private final GeneService geneService;

    public int parseEntityRowsStreaming(
            File file,
            CsvEntityRowConsumer consumer,
            int skipRows,
            Map<String, Object> parserConfig,
            UUID sourceUploadId,
            String uploadUser,
            CsvRowFailureConsumer rowFailureConsumer) throws Exception {
        return CSVParserUtil.parseEntityRowsStreaming(
                file,
                taxonomy.snapshot(),
                countryService,
                stateService,
                pathogenService,
                phenotypeService,
                ageGroupService,
                luSpecialtyService,
                luSourceService,
                drugService,
                geneService,
                consumer,
                skipRows,
                parserConfig,
                sourceUploadId,
                uploadUser,
                rowFailureConsumer);
    }
}

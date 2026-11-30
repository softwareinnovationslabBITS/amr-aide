package com.analytical.amr.util;

import com.analytical.amr.taxonomy.TaxonomySnapshot;
import com.analytical.amr.entity.*;
import com.analytical.amr.service.*;
import com.opencsv.CSVReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.BufferedReader;
import java.io.FileReader;
import java.util.*;
import java.util.UUID;
import java.util.function.Function;

/**
 * Utility class for parsing CSV files into Isolate, AntibioticResult, and
 * IsolateGene entities.
 *
 * @author vishrut.bhushan
 * @version 1.1
 */
public class CSVParserUtil {
    private static final Logger logger = LoggerFactory.getLogger(CSVParserUtil.class);

    /** Retrieves a cached entity or creates and saves a new one if absent. */
    public static <T> T getOrCreate(
            String key,
            Map<String, T> cache,
            Function<String, Optional<T>> finder,
            Function<String, T> creator,
            Function<T, T> saver) {
        return cache.computeIfAbsent(key, k -> finder.apply(k).orElseGet(() -> saver.apply(creator.apply(k))));
    }

    /** Counts the number of data rows in the CSV file, excluding the header. */
    public static int countRows(File file) throws Exception {
        int count = 0;
        try (BufferedReader bufferedReader = new BufferedReader(new FileReader(file));
                CSVReader reader = new CSVReader(bufferedReader)) {
            boolean isHeader = true;
            while (reader.readNext() != null) {
                if (isHeader) {
                    isHeader = false;
                    continue;
                }
                count++;
            }
        }
        return count;
    }

    /**
     * Parses the CSV file and streams EntityRow objects to the provided consumer.
     *
     * @return the number of rows that failed during parsing (before reaching the
     *         consumer)
     */
    /**
     * Overload of parseEntityRowsStreaming that starts from the beginning of the
     * file.
     */
    public static int parseEntityRowsStreaming(
            File file,
            TaxonomySnapshot taxonomy,
            CountryService countryService,
            StateService stateService,
            PathogenService pathogenService,
            PhenotypeService phenotypeService,
            AgeGroupService ageGroupService,
            LuSpecialtyService luSpecialtyService,
            LuSourceService luSourceService,
            DrugService drugService,
            GeneService geneService,
            CsvEntityRowConsumer consumer) throws Exception {
        return parseEntityRowsStreaming(file, taxonomy, countryService, stateService, pathogenService,
                phenotypeService, ageGroupService, luSpecialtyService, luSourceService,
                drugService, geneService, consumer, 0, null);
    }

    public static int parseEntityRowsStreaming(
            File file,
            TaxonomySnapshot taxonomy,
            CountryService countryService,
            StateService stateService,
            PathogenService pathogenService,
            PhenotypeService phenotypeService,
            AgeGroupService ageGroupService,
            LuSpecialtyService luSpecialtyService,
            LuSourceService luSourceService,
            DrugService drugService,
            GeneService geneService,
            CsvEntityRowConsumer consumer,
            int skipRows) throws Exception {
        return parseEntityRowsStreaming(file, taxonomy, countryService, stateService, pathogenService,
                phenotypeService, ageGroupService, luSpecialtyService, luSourceService,
                drugService, geneService, consumer, skipRows, null);
    }

    public static int parseEntityRowsStreaming(
            File file,
            TaxonomySnapshot taxonomy,
            CountryService countryService,
            StateService stateService,
            PathogenService pathogenService,
            PhenotypeService phenotypeService,
            AgeGroupService ageGroupService,
            LuSpecialtyService luSpecialtyService,
            LuSourceService luSourceService,
            DrugService drugService,
            GeneService geneService,
            CsvEntityRowConsumer consumer,
            int skipRows,
            Map<String, Object> parserConfig) throws Exception {
        return parseEntityRowsStreaming(file, taxonomy, countryService, stateService, pathogenService,
                phenotypeService, ageGroupService, luSpecialtyService, luSourceService,
                drugService, geneService, consumer, skipRows, parserConfig, null, null);
    }

    public static int parseEntityRowsStreaming(
            File file,
            TaxonomySnapshot taxonomy,
            CountryService countryService,
            StateService stateService,
            PathogenService pathogenService,
            PhenotypeService phenotypeService,
            AgeGroupService ageGroupService,
            LuSpecialtyService luSpecialtyService,
            LuSourceService luSourceService,
            DrugService drugService,
            GeneService geneService,
            CsvEntityRowConsumer consumer,
            int skipRows,
            Map<String, Object> parserConfig,
            UUID sourceUploadId,
            String uploadUser) throws Exception {
        return parseEntityRowsStreaming(file, taxonomy, countryService, stateService, pathogenService,
                phenotypeService, ageGroupService, luSpecialtyService, luSourceService,
                drugService, geneService, consumer, skipRows, parserConfig, sourceUploadId, uploadUser, null);
    }

    public static int parseEntityRowsStreaming(
            File file,
            TaxonomySnapshot taxonomy,
            CountryService countryService,
            StateService stateService,
            PathogenService pathogenService,
            PhenotypeService phenotypeService,
            AgeGroupService ageGroupService,
            LuSpecialtyService luSpecialtyService,
            LuSourceService luSourceService,
            DrugService drugService,
            GeneService geneService,
            CsvEntityRowConsumer consumer,
            int skipRows,
            Map<String, Object> parserConfig,
            UUID sourceUploadId,
            String uploadUser,
            CsvRowFailureConsumer rowFailureConsumer) throws Exception {

        Map<String, Country> countryCache = BoundedLookupCache.create(
            AmrIngestionConstants.Parsing.COUNTRY_LOOKUP_CACHE_MAX_ENTRIES);
        Map<String, State> stateCache = BoundedLookupCache.create(
            AmrIngestionConstants.Parsing.STATE_LOOKUP_CACHE_MAX_ENTRIES);
        Map<String, Pathogen> pathogenCache = BoundedLookupCache.create(
            AmrIngestionConstants.Parsing.PATHOGEN_LOOKUP_CACHE_MAX_ENTRIES);
        Map<String, Phenotype> phenotypeCache = BoundedLookupCache.create(
            AmrIngestionConstants.Parsing.PHENOTYPE_LOOKUP_CACHE_MAX_ENTRIES);
        Map<String, AgeGroup> ageGroupCache = BoundedLookupCache.create(
            AmrIngestionConstants.Parsing.AGE_GROUP_LOOKUP_CACHE_MAX_ENTRIES);
        Map<String, LuSpecialty> specialtyCache = BoundedLookupCache.create(
            AmrIngestionConstants.Parsing.SPECIALTY_LOOKUP_CACHE_MAX_ENTRIES);
        Map<String, LuSource> sourceCache = BoundedLookupCache.create(
            AmrIngestionConstants.Parsing.SOURCE_LOOKUP_CACHE_MAX_ENTRIES);
        Map<String, Drug> drugCache = BoundedLookupCache.create(
            AmrIngestionConstants.Parsing.DRUG_LOOKUP_CACHE_MAX_ENTRIES);
        Map<String, Gene> geneCache = BoundedLookupCache.create(
            AmrIngestionConstants.Parsing.GENE_LOOKUP_CACHE_MAX_ENTRIES);

        int parseFailures = 0;
        try (BufferedReader bufferedReader = new BufferedReader(new FileReader(file));
            CSVReader reader = new CSVReader(bufferedReader)) {
            String[] header = reader.readNext();
            if (header == null) {
                logger.warn("CSV file is empty or header is missing.");
                return 0;
            }
            Map<String, Integer> headerIndex = new HashMap<>();
            for (int i = 0; i < header.length; i++)
                headerIndex.put(header[i].trim().toLowerCase(), i);
            Map<String, Integer> mappedFieldIndexes = CsvParserConfigUtil.resolveMappedFieldIndexes(parserConfig,
                    headerIndex);
            CsvColumnLayoutPlanner.Plan columnLayout = CsvColumnLayoutPlanner.plan(header, parserConfig);
            List<int[]> antibioticPairs = columnLayout.antibioticPairs();
            int geneStart = columnLayout.geneStart();
            int geneEndExclusive = columnLayout.geneEndExclusive();

            // Skip already-processed rows for resume
            for (int s = 0; s < skipRows; s++) {
                if (reader.readNext() == null)
                    break;
            }

            String[] nextRow;
            int rowCount = skipRows;
            while ((nextRow = reader.readNext()) != null) {
                rowCount++;
                try {
                    CsvEntityRowBuilder builder = new CsvEntityRowBuilder(
                            taxonomy,
                            nextRow,
                            header,
                            mappedFieldIndexes,
                            antibioticPairs,
                            geneStart,
                            geneEndExclusive,
                            sourceUploadId,
                            uploadUser,
                            countryService,
                            stateService,
                            pathogenService,
                            phenotypeService,
                            ageGroupService,
                            luSpecialtyService,
                            luSourceService,
                            drugService,
                            geneService,
                            countryCache,
                            stateCache,
                            pathogenCache,
                            phenotypeCache,
                            ageGroupCache,
                            specialtyCache,
                            sourceCache,
                            drugCache,
                            geneCache);
                    CsvEntityRow entityRow = builder.build();
                    consumer.accept(entityRow);
                } catch (CsvUploadControlInterruptException interrupt) {
                    throw interrupt;
                } catch (Exception e) {
                    parseFailures++;
                    if (rowFailureConsumer != null) {
                        rowFailureConsumer.accept(rowCount, nextRow, e);
                    }
                    logger.error("Failed to process row={} isolateId={} : {}",
                            rowCount,
                            (nextRow != null && nextRow.length > 0 ? nextRow[0] : "n/a"),
                            e.getMessage(),
                            e);
                }
            }
        }
        return parseFailures;
    }

    static Double parseMicToDouble(String s) {
        if (s == null)
            return null;
        s = s.trim();
        if (s.isEmpty())
            return null;
        String normalized = s.replaceAll(AmrIngestionConstants.Parsing.MIC_NORMALIZE_REGEX, "");
        normalized = normalized.replaceAll("^[<>=]+", "");
        try {
            return Double.valueOf(normalized);
        } catch (NumberFormatException e) {
            logger.warn("Could not parse MIC value: {}", s);
            return null;
        }
    }

    static Integer parseIntegerValue(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.isEmpty() || normalized.equals("-")) {
            return null;
        }
        try {
            return Integer.valueOf(normalized);
        } catch (NumberFormatException e) {
            return null;
        }
    }

}

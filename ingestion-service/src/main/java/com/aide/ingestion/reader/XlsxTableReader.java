package com.aide.ingestion.reader;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;
import java.io.File;
import java.io.InputStream;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Lightweight, streaming XLSX reader using standard JDK StAX XML parser.
 * Reads the first worksheet in O(1) memory, ignoring multiple sheets,
 * formatting, styling, merged cells, and formula complexities.
 */
@Component
@Slf4j
public class XlsxTableReader {

    private final XMLInputFactory xmlInputFactory;

    public XlsxTableReader() {
        this.xmlInputFactory = XMLInputFactory.newInstance();
        this.xmlInputFactory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        this.xmlInputFactory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
    }

    public List<String> readHeaders(File file) throws Exception {
        try (ZipFile zip = new ZipFile(file)) {
            List<String> sharedStrings = readSharedStrings(zip);
            ZipEntry sheetEntry = findWorksheetEntry(zip);
            if (sheetEntry == null) {
                return Collections.emptyList();
            }
            try (InputStream is = zip.getInputStream(sheetEntry)) {
                XMLStreamReader reader = xmlInputFactory.createXMLStreamReader(is);
                List<String> headers = null;
                List<String> currentRow = null;
                String currentType = null;
                String currentRef = null;
                StringBuilder cellValue = null;

                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.START_ELEMENT) {
                        String name = reader.getLocalName();
                        if ("row".equals(name)) {
                            currentRow = new ArrayList<>();
                        } else if ("c".equals(name)) {
                            currentType = reader.getAttributeValue(null, "t");
                            currentRef = reader.getAttributeValue(null, "r");
                            cellValue = new StringBuilder();
                        }
                    } else if (event == XMLStreamConstants.CHARACTERS) {
                        if (cellValue != null) {
                            cellValue.append(reader.getText());
                        }
                    } else if (event == XMLStreamConstants.END_ELEMENT) {
                        String name = reader.getLocalName();
                        if ("c".equals(name)) {
                            String val = resolveCellValue(cellValue, currentType, sharedStrings);
                            if (currentRef != null && currentRow != null) {
                                int targetCol = colRefToIndex(currentRef);
                                while (currentRow.size() < targetCol) {
                                    currentRow.add("");
                                }
                            }
                            if (currentRow != null) {
                                currentRow.add(val != null ? val.trim() : "");
                            }
                            cellValue = null;
                            currentType = null;
                            currentRef = null;
                        } else if ("row".equals(name)) {
                            if (currentRow != null && !currentRow.isEmpty()) {
                                headers = new ArrayList<>();
                                for (String h : currentRow) {
                                    headers.add(h != null ? h.trim() : "");
                                }
                                // Trim trailing empty headers
                                while (!headers.isEmpty() && headers.get(headers.size() - 1).isEmpty()) {
                                    headers.remove(headers.size() - 1);
                                }
                                break;
                            }
                            currentRow = null;
                        }
                    }
                }
                return headers != null ? headers : Collections.emptyList();
            }
        }
    }

    public List<Map<String, Object>> sampleRows(File file, int maxRows) throws Exception {
        List<Map<String, Object>> sample = new ArrayList<>(maxRows);
        streamRows(file, 0, row -> {
            if (sample.size() < maxRows) {
                sample.add(row);
            }
        });
        return sample;
    }

    public int streamRows(File file, int skipRows, Consumer<Map<String, Object>> rowConsumer) throws Exception {
        try (ZipFile zip = new ZipFile(file)) {
            List<String> sharedStrings = readSharedStrings(zip);
            ZipEntry sheetEntry = findWorksheetEntry(zip);
            if (sheetEntry == null) {
                return 0;
            }

            try (InputStream is = zip.getInputStream(sheetEntry)) {
                XMLStreamReader reader = xmlInputFactory.createXMLStreamReader(is);
                List<String> headers = null;
                List<String> currentRow = null;
                String currentType = null;
                String currentRef = null;
                StringBuilder cellValue = null;
                int dataRowIndex = 0;
                int processed = 0;

                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.START_ELEMENT) {
                        String name = reader.getLocalName();
                        if ("row".equals(name)) {
                            currentRow = new ArrayList<>();
                        } else if ("c".equals(name)) {
                            currentType = reader.getAttributeValue(null, "t");
                            currentRef = reader.getAttributeValue(null, "r");
                            cellValue = new StringBuilder();
                        }
                    } else if (event == XMLStreamConstants.CHARACTERS) {
                        if (cellValue != null) {
                            cellValue.append(reader.getText());
                        }
                    } else if (event == XMLStreamConstants.END_ELEMENT) {
                        String name = reader.getLocalName();
                        if ("c".equals(name)) {
                            String val = resolveCellValue(cellValue, currentType, sharedStrings);
                            if (currentRef != null && currentRow != null) {
                                int targetCol = colRefToIndex(currentRef);
                                while (currentRow.size() < targetCol) {
                                    currentRow.add("");
                                }
                            }
                            if (currentRow != null) {
                                currentRow.add(val != null ? val : "");
                            }
                            cellValue = null;
                            currentType = null;
                            currentRef = null;
                        } else if ("row".equals(name)) {
                            if (currentRow != null && !currentRow.isEmpty()) {
                                if (headers == null) {
                                    headers = new ArrayList<>();
                                    for (String h : currentRow) {
                                        headers.add(h != null ? h.trim() : "");
                                    }
                                    while (!headers.isEmpty() && headers.get(headers.size() - 1).isEmpty()) {
                                        headers.remove(headers.size() - 1);
                                    }
                                } else {
                                    if (dataRowIndex >= skipRows) {
                                        Map<String, Object> rowMap = new LinkedHashMap<>(headers.size());
                                        for (int i = 0; i < headers.size(); i++) {
                                            String colName = headers.get(i);
                                            String val = i < currentRow.size() ? currentRow.get(i) : "";
                                            rowMap.put(colName, val);
                                        }
                                        rowConsumer.accept(rowMap);
                                        processed++;
                                    }
                                    dataRowIndex++;
                                }
                            }
                            currentRow = null;
                        }
                    }
                }
                return processed;
            }
        }
    }

    public int countRows(File file) throws Exception {
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry sheetEntry = findWorksheetEntry(zip);
            if (sheetEntry == null) return 0;
            try (InputStream is = zip.getInputStream(sheetEntry)) {
                XMLStreamReader reader = xmlInputFactory.createXMLStreamReader(is);
                int rowCount = 0;
                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.START_ELEMENT && "row".equals(reader.getLocalName())) {
                        rowCount++;
                    }
                }
                return Math.max(0, rowCount - 1);
            }
        }
    }

    private List<String> readSharedStrings(ZipFile zip) {
        List<String> list = new ArrayList<>();
        ZipEntry entry = zip.getEntry("xl/sharedStrings.xml");
        if (entry == null) return list;

        try (InputStream is = zip.getInputStream(entry)) {
            XMLStreamReader reader = xmlInputFactory.createXMLStreamReader(is);
            StringBuilder sb = null;
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    if ("si".equals(reader.getLocalName())) {
                        sb = new StringBuilder();
                    }
                } else if (event == XMLStreamConstants.CHARACTERS) {
                    if (sb != null) {
                        sb.append(reader.getText());
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    if ("si".equals(reader.getLocalName())) {
                        list.add(sb != null ? sb.toString() : "");
                        sb = null;
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("Could not read sharedStrings.xml from {}: {}", zip.getName(), ex.getMessage());
        }
        return list;
    }

    private ZipEntry findWorksheetEntry(ZipFile zip) {
        ZipEntry entry = zip.getEntry("xl/worksheets/sheet1.xml");
        if (entry != null) return entry;
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry e = entries.nextElement();
            if (e.getName().startsWith("xl/worksheets/sheet") && e.getName().endsWith(".xml")) {
                return e;
            }
        }
        return null;
    }

    private String resolveCellValue(StringBuilder cellValue, String type, List<String> sharedStrings) {
        if (cellValue == null) return "";
        String raw = cellValue.toString();
        if ("s".equals(type)) {
            try {
                int idx = Integer.parseInt(raw.trim());
                if (idx >= 0 && idx < sharedStrings.size()) {
                    return sharedStrings.get(idx);
                }
            } catch (NumberFormatException ignored) {}
        }
        return raw;
    }

    private static int colRefToIndex(String ref) {
        int col = 0;
        for (int i = 0; i < ref.length(); i++) {
            char ch = ref.charAt(i);
            if (ch >= 'A' && ch <= 'Z') {
                col = col * 26 + (ch - 'A' + 1);
            } else {
                break;
            }
        }
        return col > 0 ? col - 1 : 0;
    }
}

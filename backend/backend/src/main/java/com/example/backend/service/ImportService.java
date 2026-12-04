package com.example.backend.service;

import com.example.backend.dto.ImportDtos.*;
import com.example.backend.model.DataRecord;
import com.example.backend.model.Dataset;
import com.example.backend.model.DatasetColumn;
import com.example.backend.model.FieldType;
import com.example.backend.model.ImportJob;
import com.example.backend.model.User;
import com.example.backend.repository.DataRecordRepository;
import com.example.backend.repository.DatasetColumnRepository;
import com.example.backend.repository.DatasetRepository;
import com.example.backend.repository.ImportJobRepository;
import com.example.backend.security.CurrentUserService;
import com.opencsv.CSVParserBuilder;
import com.opencsv.CSVReader;
import com.opencsv.CSVReaderBuilder;
import com.opencsv.exceptions.CsvException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ImportService {

    private static final int MAX_ROWS = 20_000;
    private static final int MAX_COLS = 200;
    private static final int MAX_ISSUES = 50;
    private static final Object INVALID = new Object();

    private final DatasetRepository datasets;
    private final DatasetColumnRepository columns;
    private final DataRecordRepository records;
    private final ImportJobRepository jobs;
    private final CurrentUserService currentUser;

    public ImportService(DatasetRepository datasets,
                         DatasetColumnRepository columns,
                         DataRecordRepository records,
                         ImportJobRepository jobs,
                         CurrentUserService currentUser) {
        this.datasets = datasets;
        this.columns = columns;
        this.records = records;
        this.jobs = jobs;
        this.currentUser = currentUser;
    }

    public record ParsedTable(List<String> sheets, String sheet, List<List<String>> rows, int headerRow) {}

    // ------------------------------------------------------------ preview

    public PreviewResponse preview(MultipartFile file, String sheet) {
        ParsedTable table = parse(file, sheet);
        List<String> heads = headers(table.rows().get(0));
        List<List<String>> data = table.rows().subList(1, table.rows().size());

        List<PreviewColumn> cols = new ArrayList<>();
        for (int i = 0; i < heads.size(); i++) {
            List<String> values = new ArrayList<>();
            for (List<String> row : data) {
                values.add(row.get(i));
            }
            cols.add(new PreviewColumn(i, heads.get(i), detectType(values)));
        }
        List<List<String>> sample = new ArrayList<>(data.subList(0, Math.min(10, data.size())));
        return new PreviewResponse(file.getOriginalFilename(), table.sheets(), table.sheet(),
                data.size(), cols, sample);
    }

    // ------------------------------------------------------------ import

    @Transactional
    public ImportSummary importFile(MultipartFile file, String sheet, String datasetName,
                                    List<ColumnMapping> mappings) {
        User owner = currentUser.getCurrentUser();

        if (datasetName == null || datasetName.isBlank()) {
            throw bad("Dataset name is required");
        }
        if (mappings == null) {
            throw bad("No column settings were sent");
        }
        ParsedTable table = parse(file, sheet);
        int width = table.rows().get(0).size();

        List<ColumnMapping> active = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (ColumnMapping m : mappings) {
            if (m.skip()) {
                continue;
            }
            if (m.index() < 0 || m.index() >= width) {
                throw bad("Invalid column position " + m.index());
            }
            String name = m.name() == null ? "" : m.name().trim();
            if (name.isEmpty()) {
                throw bad("Every imported column needs a name");
            }
            if (!names.add(name.toLowerCase())) {
                throw bad("Two columns are named \"" + name + "\". Rename one of them.");
            }
            active.add(new ColumnMapping(m.index(), name,
                    m.type() == null ? FieldType.TEXT : m.type(), false));
        }
        if (active.isEmpty()) {
            throw bad("Select at least one column to import");
        }

        Dataset newDataset = new Dataset(datasetName.trim());
        newDataset.setOwner(owner);
        Dataset dataset = datasets.save(newDataset);

        for (int i = 0; i < active.size(); i++) {
            columns.save(new DatasetColumn(dataset, active.get(i).name(), active.get(i).type(), i));
        }

        List<DataRecord> toSave = new ArrayList<>();
        List<String> issues = new ArrayList<>();
        Set<List<String>> seen = new HashSet<>();
        int skipped = 0;
        int failed = 0;

        for (int i = 1; i < table.rows().size(); i++) {
            List<String> row = table.rows().get(i);
            int rowNumber = table.headerRow() + i;

            List<String> raw = new ArrayList<>();
            for (ColumnMapping m : active) {
                raw.add(row.get(m.index()));
            }
            if (raw.stream().allMatch(String::isBlank)) {
                skipped++;
                continue;
            }
            if (!seen.add(raw)) {
                skipped++;
                addIssue(issues, "Row " + rowNumber + " skipped: duplicate of an earlier row");
                continue;
            }

            Map<String, Object> data = new LinkedHashMap<>();
            String problem = null;
            for (int c = 0; c < active.size(); c++) {
                ColumnMapping m = active.get(c);
                Object value = coerce(m.type(), raw.get(c));
                if (value == INVALID) {
                    problem = "Row " + rowNumber + ", column \"" + m.name() + "\": \""
                            + raw.get(c) + "\" is not a valid " + m.type().name().toLowerCase();
                    break;
                }
                data.put(m.name(), value);
            }
            if (problem != null) {
                failed++;
                addIssue(issues, problem);
                continue;
            }
            toSave.add(new DataRecord(dataset, data));
        }

        if (toSave.isEmpty()) {
            throw bad("No rows could be imported" + (issues.isEmpty() ? "" : ". " + issues.get(0)));
        }
        records.saveAll(toSave);

        ImportJob job = new ImportJob(file.getOriginalFilename(), table.sheet(), dataset.getId(),
                dataset.getName(), toSave.size(), skipped, failed);
        job.setOwner(owner);
        jobs.save(job);

        return new ImportSummary(dataset.getId(), dataset.getName(), toSave.size(),
                skipped, failed, issues);
    }

    public List<ImportJobDto> history() {
        User owner = currentUser.getCurrentUser();
        return jobs.findTop50ByOwnerIdOrderByIdDesc(owner.getId()).stream()
                .map(j -> new ImportJobDto(j.getId(), j.getFileName(), j.getSheetName(),
                        j.getDatasetName(), j.getImported(), j.getSkipped(), j.getFailed(),
                        j.getCreatedAt()))
                .toList();
    }

    // ------------------------------------------------------------ reading files

    public ParsedTable parse(MultipartFile file, String sheet) {
        if (file == null || file.isEmpty()) {
            throw bad("Please choose a file");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        try {
            ParsedTable table;
            if (name.endsWith(".csv") || name.endsWith(".tsv") || name.endsWith(".txt")) {
                table = parseCsv(file);
            } else if (name.endsWith(".xlsx") || name.endsWith(".xls")) {
                table = parseExcel(file, sheet);
            } else {
                throw bad("Unsupported file type. Please use .xlsx, .xls or .csv");
            }
            if (table.rows().size() - 1 > MAX_ROWS) {
                throw bad("The file has more than " + MAX_ROWS + " rows");
            }
            return table;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw bad("Could not read the file: " + e.getMessage());
        }
    }

    private ParsedTable parseExcel(MultipartFile file, String sheet) throws IOException {
        try (InputStream in = file.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {
            List<String> sheets = new ArrayList<>();
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                sheets.add(wb.getSheetName(i));
            }
            if (sheets.isEmpty()) {
                throw bad("The workbook has no sheets");
            }
            String chosen = sheet != null && sheets.contains(sheet) ? sheet : sheets.get(0);
            Sheet s = wb.getSheet(chosen);

            List<List<String>> rows = new ArrayList<>();
            for (int r = 0; r <= s.getLastRowNum(); r++) {
                if (rows.size() > MAX_ROWS + 1000) {
                    throw bad("The sheet has more than " + MAX_ROWS + " rows");
                }
                Row row = s.getRow(r);
                List<String> cells = new ArrayList<>();
                if (row != null) {
                    int n = Math.min(Math.max(row.getLastCellNum(), 0), MAX_COLS);
                    for (int c = 0; c < n; c++) {
                        cells.add(cellText(row.getCell(c)));
                    }
                }
                rows.add(cells);
            }
            return finish(sheets, chosen, rows);
        }
    }

    private ParsedTable parseCsv(MultipartFile file) throws IOException, CsvException {
        String text = decode(file.getBytes());
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        char separator = detectSeparator(text);

        List<List<String>> rows = new ArrayList<>();
        try (CSVReader reader = new CSVReaderBuilder(new StringReader(text))
                .withCSVParser(new CSVParserBuilder().withSeparator(separator).build())
                .build()) {
            for (String[] line : reader.readAll()) {
                if (rows.size() > MAX_ROWS + 1000) {
                    throw bad("The file has more than " + MAX_ROWS + " rows");
                }
                List<String> cells = new ArrayList<>();
                for (int c = 0; c < Math.min(line.length, MAX_COLS); c++) {
                    cells.add(line[c] == null ? "" : line[c].trim());
                }
                rows.add(cells);
            }
        }
        return finish(List.of("CSV"), "CSV", rows);
    }

    private static String decode(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    private static char detectSeparator(String text) {
        int newline = text.indexOf('\n');
        String first = newline < 0 ? text : text.substring(0, newline);
        int commas = count(first, ',');
        int semicolons = count(first, ';');
        int tabs = count(first, '\t');
        if (tabs > commas && tabs >= semicolons) {
            return '\t';
        }
        if (semicolons > commas) {
            return ';';
        }
        return ',';
    }

    private static int count(String s, char ch) {
        int n = 0;
        for (char c : s.toCharArray()) {
            if (c == ch) {
                n++;
            }
        }
        return n;
    }

    private static String cellText(Cell cell) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA
                ? cell.getCachedFormulaResultType()
                : cell.getCellType();
        switch (type) {
            case NUMERIC: {
                if (DateUtil.isCellDateFormatted(cell)) {
                    LocalDateTime dt = cell.getLocalDateTimeCellValue();
                    if (dt == null) {
                        return "";
                    }
                    return dt.toLocalTime().equals(LocalTime.MIDNIGHT)
                            ? dt.toLocalDate().toString()
                            : dt.toString();
                }
                double d = cell.getNumericCellValue();
                if (d == Math.rint(d) && Math.abs(d) < 1e15) {
                    return String.valueOf((long) d);
                }
                return BigDecimal.valueOf(d).stripTrailingZeros().toPlainString();
            }
            case STRING:
                return cell.getStringCellValue().trim();
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            default:
                return "";
        }
    }

    /** Removes blank rows at the start and end, and unused columns, and makes every row the same width. */
    private static ParsedTable finish(List<String> sheets, String sheet, List<List<String>> rows) {
        int start = 0;
        while (start < rows.size() && isBlankRow(rows.get(start))) {
            start++;
        }
        int end = rows.size();
        while (end > start && isBlankRow(rows.get(end - 1))) {
            end--;
        }
        if (start >= end) {
            throw bad("The file is empty");
        }
        List<List<String>> trimmed = rows.subList(start, end);

        int width = 0;
        for (List<String> r : trimmed) {
            for (int c = r.size() - 1; c >= width; c--) {
                if (!r.get(c).isBlank()) {
                    width = c + 1;
                    break;
                }
            }
        }

        List<List<String>> normalized = new ArrayList<>();
        for (List<String> r : trimmed) {
            List<String> padded = new ArrayList<>();
            for (int c = 0; c < width; c++) {
                padded.add(c < r.size() ? r.get(c) : "");
            }
            normalized.add(padded);
        }
        return new ParsedTable(sheets, sheet, normalized, start + 1);
    }

    private static boolean isBlankRow(List<String> row) {
        for (String cell : row) {
            if (!cell.isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static List<String> headers(List<String> headerRow) {
        List<String> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        for (int i = 0; i < headerRow.size(); i++) {
            String h = headerRow.get(i).trim();
            if (h.isEmpty()) {
                h = "Column " + (i + 1);
            }
            String candidate = h;
            int n = 2;
            while (!used.add(candidate.toLowerCase())) {
                candidate = h + " (" + n++ + ")";
            }
            out.add(candidate);
        }
        return out;
    }

    // ------------------------------------------------------------ types and validation

    private static FieldType detectType(List<String> values) {
        boolean any = false;
        boolean allBool = true;
        boolean allNumber = true;
        boolean allDate = true;
        for (String v : values) {
            if (v.isBlank()) {
                continue;
            }
            any = true;
            String t = v.trim().toLowerCase();
            if (!(t.equals("true") || t.equals("false") || t.equals("yes") || t.equals("no"))) {
                allBool = false;
            }
            if (parseNumber(v) == null) {
                allNumber = false;
            }
            if (parseDate(v) == null) {
                allDate = false;
            }
        }
        if (!any) {
            return FieldType.TEXT;
        }
        if (allBool) {
            return FieldType.BOOLEAN;
        }
        if (allNumber) {
            return FieldType.NUMBER;
        }
        if (allDate) {
            return FieldType.DATE;
        }
        return FieldType.TEXT;
    }

    private static Object coerce(FieldType type, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String s = raw.trim();
        switch (type) {
            case NUMBER: {
                Object n = parseNumber(s);
                return n == null ? INVALID : n;
            }
            case BOOLEAN: {
                Boolean b = parseBoolean(s);
                return b == null ? INVALID : b;
            }
            case DATE: {
                String d = parseDate(s);
                return d == null ? INVALID : d;
            }
            default:
                return s;
        }
    }

    /** Returns a Long or Double, or null. Values with leading zeros (like 007) stay text. */
    private static Object parseNumber(String s) {
        String t = s.trim();
        if (t.matches("-?\\d{1,3}(,\\d{3})+(\\.\\d+)?")) {
            t = t.replace(",", "");
        }
        if (!t.matches("-?\\d+(\\.\\d+)?")) {
            return null;
        }
        if (t.matches("-?0\\d+.*")) {
            return null;
        }
        try {
            if (!t.contains(".")) {
                return Long.parseLong(t);
            }
            return Double.parseDouble(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Boolean parseBoolean(String s) {
        String t = s.trim().toLowerCase();
        if (t.equals("true") || t.equals("yes") || t.equals("1")) {
            return Boolean.TRUE;
        }
        if (t.equals("false") || t.equals("no") || t.equals("0")) {
            return Boolean.FALSE;
        }
        return null;
    }

    /** Returns an ISO date (yyyy-MM-dd) or null. */
    private static String parseDate(String s) {
        String t = s.trim();
        try {
            if (t.matches("\\d{4}-\\d{2}-\\d{2}([T ].*)?")) {
                return LocalDate.parse(t.substring(0, 10)).toString();
            }
            if (t.matches("\\d{4}/\\d{1,2}/\\d{1,2}")) {
                String[] p = t.split("/");
                return LocalDate.of(Integer.parseInt(p[0]), Integer.parseInt(p[1]),
                        Integer.parseInt(p[2])).toString();
            }
        } catch (DateTimeException | NumberFormatException e) {
            return null;
        }
        return null;
    }

    private static void addIssue(List<String> issues, String message) {
        if (issues.size() < MAX_ISSUES) {
            issues.add(message);
        }
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}

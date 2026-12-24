package com.freshbite.admin;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import com.freshbite.common.UserMessages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * The staff sales report page and its two CSV downloads (F8; specs/005-sales-reports
 * contracts/report-routes.md). This class only translates HTTP: every rule lives in
 * {@link SalesReportService}. Everything here is a read-only GET, so there is no form post, no
 * background request and nothing for CSRF to protect (research.md R6).
 */
@Controller
public class SalesReportController {

    private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final SalesReportService service;
    private final SalesCsvWriter csv;

    public SalesReportController(SalesReportService service, SalesCsvWriter csv) {
        this.service = service;
        this.csv = csv;
    }

    @GetMapping("/admin/reports")
    public String report(@RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to, Model model, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        ReportRequest request = service.read(from, to);
        model.addAttribute("reportRequest", request);
        if (request.showsFigures()) {
            model.addAttribute("report", service.build(request.range()));
        }
        model.addAttribute("noSalesText", UserMessages.REPORT_NO_SALES);
        return "admin/reports";
    }

    @GetMapping("/admin/reports/daily-sales.csv")
    public ResponseEntity<byte[]> dailySales(@RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to, HttpServletRequest http) {
        return download(from, to, http, csv::dailySales, csv::dailyFileName);
    }

    @GetMapping("/admin/reports/top-dishes.csv")
    public ResponseEntity<byte[]> topDishes(@RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to, HttpServletRequest http) {
        return download(from, to, http, csv::topDishes, csv::topDishesFileName);
    }

    /**
     * An accepted range gets its file; any other range gets no file and a 303 to the report page
     * with the same From/To, where the matching F8 message is shown (FR-029, FR-008a). Never an
     * {@code #anchor}.
     */
    private ResponseEntity<byte[]> download(String from, String to, HttpServletRequest http,
            Function<SalesReport, byte[]> body, Function<ReportRange, String> fileName) {
        ReportRequest request = service.read(from, to);
        if (!request.acceptedForDownload()) {
            return ResponseEntity.status(HttpStatus.SEE_OTHER)
                    .header(HttpHeaders.LOCATION, backToPage(http.getContextPath(), from, to))
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .build();
        }
        SalesReport report = service.build(request.range());
        return ResponseEntity.ok()
                .contentType(CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName.apply(request.range())).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(body.apply(report));
    }

    /** /admin/reports with the raw From/To sent, each value fully encoded. */
    static String backToPage(String contextPath, String from, String to) {
        UriComponentsBuilder page = UriComponentsBuilder.fromPath(contextPath + "/admin/reports");
        Map<String, String> values = new LinkedHashMap<>();
        if (from != null) {
            page.queryParam("from", "{from}");
            values.put("from", from);
        }
        if (to != null) {
            page.queryParam("to", "{to}");
            values.put("to", to);
        }
        // Encoding the template first, then the values strictly, turns & + = # and spaces into %XX.
        return page.encode().buildAndExpand(values).toUriString();
    }
}

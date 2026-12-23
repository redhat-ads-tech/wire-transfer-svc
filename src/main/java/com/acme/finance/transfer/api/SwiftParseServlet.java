package com.acme.finance.transfer.api;

import java.io.IOException;
import java.io.BufferedReader;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.acme.finance.transfer.partner.SwiftMessageParser;

/**
 * REST endpoint for partner SWIFT XML ingestion. Accepts XML in the POST body
 * and returns the JSONML array. Used by the settlement batch ingest and by
 * partner bank API integrations.
 */
public class SwiftParseServlet extends HttpServlet {

    private final SwiftMessageParser parser = new SwiftMessageParser();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = req.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }
        String xml = body.toString().trim();
        if (xml.isEmpty()) {
            resp.setStatus(400);
            resp.setContentType("application/json");
            resp.getWriter().write("{\"error\":\"Empty request body\"}");
            return;
        }
        try {
            String result = parser.toJsonArray(xml).toString();
            resp.setStatus(200);
            resp.setContentType("application/json");
            resp.getWriter().write(result);
        } catch (Exception e) {
            resp.setStatus(500);
            resp.setContentType("application/json");
            resp.getWriter().write("{\"error\":\"Parse error\"}");
        }
        // StackOverflowError is NOT caught here — it propagates and kills
        // the request thread, just like the real TransactionAction would.
    }
}

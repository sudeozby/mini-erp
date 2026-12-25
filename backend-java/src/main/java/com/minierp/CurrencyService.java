package com.minierp;

import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

@Service
public class CurrencyService {
    @FunctionalInterface interface Source { String read() throws Exception; }
    public record Rates(LocalDate kur_tarihi, BigDecimal usd_tl, BigDecimal eur_tl,
                        Instant alinma_zamani, boolean eski_veri, String kaynak) {}
    private final Source source;
    private final Clock clock;
    private Rates lastSuccess;
    private Instant retryAt = Instant.MIN;
    private boolean lastAttemptFailed;

    public CurrencyService() { this(CurrencyService::download, Clock.systemUTC()); }
    CurrencyService(Source source, Clock clock) { this.source=source; this.clock=clock; }

    private static String download() throws Exception {
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var request=HttpRequest.newBuilder(URI.create("https://www.tcmb.gov.tr/kurlar/today.xml"))
            .timeout(Duration.ofSeconds(8)).GET().build();
        var response=client.send(request,HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if(response.statusCode()!=200) throw new IllegalStateException("Kur kaynağına ulaşılamadı.");
        return response.body();
    }

    public synchronized Rates latest() {
        Instant now=clock.instant();
        if(!now.isBefore(retryAt)) {
            try {
                lastSuccess=parse(source.read(),now);
                lastAttemptFailed=false;
                retryAt=now.plus(Duration.ofMinutes(15));
            } catch(Exception e) {
                if(e instanceof InterruptedException) Thread.currentThread().interrupt();
                lastAttemptFailed=true;
                retryAt=now.plusSeconds(30);
            }
        }
        if(lastSuccess==null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
            "Kur bilgisi şu anda alınamıyor. TL tutarları kullanılmaya devam eder.");
        return new Rates(lastSuccess.kur_tarihi(),lastSuccess.usd_tl(),lastSuccess.eur_tl(),
            lastSuccess.alinma_zamani(),lastAttemptFailed,"TCMB döviz satış");
    }

    static Rates parse(String xml, Instant received) throws Exception {
        if(xml==null || xml.length()>1_000_000) throw new IllegalArgumentException("Geçersiz kur yanıtı.");
        var factory=DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING,true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD,"");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA,"");
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        var root=factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml))).getDocumentElement();
        var date=LocalDate.parse(root.getAttribute("Tarih"),DateTimeFormatter.ofPattern("dd.MM.uuuu"));
        return new Rates(date,rate(root,"USD"),rate(root,"EUR"),received,false,"TCMB döviz satış");
    }

    private static BigDecimal rate(Element root,String code) {
        var currencies=root.getElementsByTagName("Currency");
        for(int i=0;i<currencies.getLength();i++) {
            var node=(Element)currencies.item(i);
            if(!code.equals(node.getAttribute("CurrencyCode"))) continue;
            var unit=new BigDecimal(node.getElementsByTagName("Unit").item(0).getTextContent().trim());
            var selling=new BigDecimal(node.getElementsByTagName("ForexSelling").item(0).getTextContent().trim().replace(',','.'));
            if(unit.signum()<=0 || selling.signum()<=0) throw new IllegalArgumentException("Kur pozitif olmalıdır.");
            return selling.divide(unit,10,RoundingMode.HALF_UP);
        }
        throw new IllegalArgumentException("Kur eksik: "+code);
    }
}

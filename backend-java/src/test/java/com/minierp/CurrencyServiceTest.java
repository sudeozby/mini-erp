package com.minierp;
import java.time.*;
import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
class CurrencyServiceTest {
 static final String XML="<Tarih_Date Tarih='25.12.2026'><Currency CurrencyCode='USD'><Unit>1</Unit><ForexSelling>50.0000</ForexSelling></Currency><Currency CurrencyCode='EUR'><Unit>10</Unit><ForexSelling>550.0000</ForexSelling></Currency></Tarih_Date>";
 @Test void parsesDateSellingRateAndUnit() throws Exception {var rates=CurrencyService.parse(XML,Instant.EPOCH);assertEquals(LocalDate.of(2026,12,25),rates.kur_tarihi());assertEquals(0,new BigDecimal("50").compareTo(rates.usd_tl()));assertEquals(0,new BigDecimal("55").compareTo(rates.eur_tl()));}
 @Test void missingOrZeroRatesAreRejected(){assertThrows(Exception.class,()->CurrencyService.parse(XML.replace("EUR","GBP"),Instant.EPOCH));assertThrows(Exception.class,()->CurrencyService.parse(XML.replace("50.0000","0"),Instant.EPOCH));}
 @Test void externalEntitiesAreRejected(){assertThrows(Exception.class,()->CurrencyService.parse("<!DOCTYPE foo [<!ENTITY xxe SYSTEM 'file:///not-read'>]><Tarih_Date/>",Instant.EPOCH));}
 @Test void cachedRatesAvoidRepeatedNetworkCalls(){var calls=new AtomicInteger();var service=new CurrencyService(()->{calls.incrementAndGet();return XML;},Clock.fixed(Instant.EPOCH,ZoneOffset.UTC));service.latest();service.latest();assertEquals(1,calls.get());}
 @Test void unavailableSourceDoesNotInventRates(){var service=new CurrencyService(()->{throw new IllegalStateException();},Clock.systemUTC());assertEquals(503,assertThrows(ResponseStatusException.class,service::latest).getStatusCode().value());}
 @Test void expiredCacheIsMarkedWhenRefreshFails(){final Instant[] now={Instant.EPOCH};Clock clock=new Clock(){public java.time.ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(java.time.ZoneId zone){return this;}public Instant instant(){return now[0];}};var calls=new AtomicInteger();var service=new CurrencyService(()->{if(calls.getAndIncrement()>0)throw new IllegalStateException();return XML;},clock);assertFalse(service.latest().eski_veri());now[0]=Instant.EPOCH.plusSeconds(901);assertTrue(service.latest().eski_veri());}
}

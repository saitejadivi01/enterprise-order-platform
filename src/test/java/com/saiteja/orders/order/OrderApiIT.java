package com.saiteja.orders.order;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
@TestPropertySource(properties="app.demo.password=integration-test-only")
class OrderApiIT {
    @LocalServerPort int port;
    @Autowired JdbcClient jdbc;
    final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    final String body = "{\"sku\":\"SKU\",\"quantity\":2}";
    @BeforeEach void reset() {
        jdbc.sql("TRUNCATE order_events,idempotency_keys,orders,inventory").update();
        jdbc.sql("INSERT INTO inventory(sku,available) VALUES ('SKU',3)").update();
    }
    HttpResponse<String> request(String method,String path,String user,String key,String payload) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:"+port+path)).timeout(Duration.ofSeconds(10));
        if(user!=null) builder.header("Authorization","Basic "+Base64.getEncoder().encodeToString((user+":integration-test-only").getBytes(StandardCharsets.UTF_8)));
        if(key!=null) builder.header("Idempotency-Key",key);
        if(payload!=null) builder.header("Content-Type","application/json");
        return http.send(builder.method(method,payload==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(payload)).build(),HttpResponse.BodyHandlers.ofString());
    }
    final String api="/api/v1/orders";
    int stock(){return jdbc.sql("SELECT available FROM inventory WHERE sku='SKU'").query(Integer.class).single();}
    long countEvents(){return jdbc.sql("SELECT count(*) FROM order_events").query(Long.class).single();}
    @Test void retryOwnershipAndCancellation() throws Exception {
        assertEquals(401,request("GET",api,null,null,null).statusCode());
        var first=request("POST",api,"demo","key",body);
        assertEquals(201,first.statusCode(),first.body());
        String location=first.headers().firstValue("Location").orElseThrow();
        assertEquals(200,request("POST",api,"demo","key",body).statusCode());
        assertEquals(1,stock());
        assertEquals(404,request("GET",location,"other",null,null).statusCode());
        assertEquals(409,request("POST",api,"demo","key","{\"sku\":\"SKU\",\"quantity\":1}").statusCode());
        assertEquals(200,request("POST",location+"/cancel","demo",null,null).statusCode());
        assertEquals(200,request("POST",location+"/cancel","demo",null,null).statusCode());
        assertEquals(409,request("POST",location+"/confirm","demo",null,null).statusCode());
        assertEquals(3,stock()); assertEquals(2,countEvents());
    }
    @Test void concurrentRequestsCannotOversell() throws Exception {
        try(var pool=Executors.newFixedThreadPool(2)) {
            var gate=new CountDownLatch(1);
            var a=pool.submit(()->{gate.await();return request("POST",api,"demo","a",body).statusCode();});
            var b=pool.submit(()->{gate.await();return request("POST",api,"demo","b",body).statusCode();});
            gate.countDown();
            assertEquals(java.util.List.of(201,409),java.util.stream.Stream.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS)).sorted().toList());
        }
        assertEquals(1,stock()); assertEquals(1,countEvents());
        assertEquals(1L,jdbc.sql("SELECT count(*) FROM idempotency_keys").query(Long.class).single());
    }
    @Test void concurrentSameKeyCreatesOnlyOneOrder() throws Exception {
        try(var pool=Executors.newFixedThreadPool(2)) {
            var gate=new CountDownLatch(1);
            var a=pool.submit(()->{gate.await();return request("POST",api,"demo","same",body).statusCode();});
            var b=pool.submit(()->{gate.await();return request("POST",api,"demo","same",body).statusCode();});
            gate.countDown();
            assertEquals(java.util.List.of(200,201),java.util.stream.Stream.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS)).sorted().toList());
        }
        assertEquals(1,stock()); assertEquals(1,countEvents());
    }
    @Test void failedReservationDoesNotConsumeKey() throws Exception {
        assertEquals(409,request("POST",api,"demo","retry","{\"sku\":\"SKU\",\"quantity\":4}").statusCode());
        assertEquals(201,request("POST",api,"demo","retry",body).statusCode());
        assertEquals(1,stock());
    }
    @Test void confirmConsumesReservationAndValidatesInput() throws Exception {
        assertEquals(400,request("POST",api,"demo","bad","{\"sku\":\"SKU\",\"quantity\":0}").statusCode());
        var created=request("POST",api,"demo","ok",body);
        assertEquals(201,created.statusCode());
        var path=created.headers().firstValue("Location").orElseThrow();
        assertEquals(200,request("POST",path+"/confirm","demo",null,null).statusCode());
        assertEquals(409,request("POST",path+"/cancel","demo",null,null).statusCode());
        assertEquals(1,stock()); assertEquals(2,countEvents());
    }
}

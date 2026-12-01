package com.example.wallet;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class WalletApiTest {

    @Autowired
    MockMvc mvc;

    private String newAccount(String name) throws Exception {
        String body = mvc.perform(post("/api/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ownerName\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void deposit(String id, long paise) throws Exception {
        mvc.perform(post("/api/accounts/" + id + "/deposits").contentType(MediaType.APPLICATION_JSON)
                .content("{\"amountPaise\":" + paise + "}")).andExpect(status().isCreated());
    }

    @Test
    void endToEnd_depositTransferAndRefusal() throws Exception {
        String a = newAccount("a");
        String b = newAccount("b");
        deposit(a, 5_000);

        // works
        mvc.perform(post("/api/transfers").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "api-key-1")
                        .content("{\"fromAccountId\":\"" + a + "\",\"toAccountId\":\"" + b + "\",\"amountPaise\":2000}"))
                .andExpect(status().isCreated());

        // same key again: replayed, no second effect
        mvc.perform(post("/api/transfers").contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "api-key-1")
                        .content("{\"fromAccountId\":\"" + a + "\",\"toAccountId\":\"" + b + "\",\"amountPaise\":2000}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"));

        mvc.perform(get("/api/accounts/" + a + "/balance"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.balancePaise").value(3_000));
        mvc.perform(get("/api/accounts/" + b + "/balance"))
                .andExpect(jsonPath("$.balancePaise").value(2_000));

        // refused: more than the balance -> 422, balances untouched
        mvc.perform(post("/api/transfers").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":\"" + a + "\",\"toAccountId\":\"" + b + "\",\"amountPaise\":999999}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/accounts/" + a + "/balance"))
                .andExpect(jsonPath("$.balancePaise").value(3_000));
    }

    @Test
    void unknownAccount_is404_andBadAmount_is400() throws Exception {
        mvc.perform(get("/api/accounts/nope/balance")).andExpect(status().isNotFound());

        String a = newAccount("a");
        mvc.perform(post("/api/accounts/" + a + "/deposits").contentType(MediaType.APPLICATION_JSON)
                .content("{\"amountPaise\":-5}")).andExpect(status().isBadRequest());
    }
}

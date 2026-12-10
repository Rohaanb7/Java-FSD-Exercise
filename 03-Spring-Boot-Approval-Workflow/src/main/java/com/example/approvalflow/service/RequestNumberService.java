package com.example.approvalflow.service;

import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.repository.RequestRepository;
import org.springframework.stereotype.Service;

import java.time.Year;
import java.time.ZoneOffset;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class RequestNumberService {

    private final RequestRepository requestRepository;
    private final ConcurrentHashMap<Integer, AtomicInteger> yearlyCounters = new ConcurrentHashMap<>();

    public RequestNumberService(RequestRepository requestRepository) {
        this.requestRepository = requestRepository;
    }

    /**
     * Generates a unique sequential request number per year without adding a third MongoDB collection.
     */
    public synchronized String nextRequestNumber() {
        int year = Year.now(ZoneOffset.UTC).getValue();
        String prefix = "REQ-" + year + "-";

        int dbMax = requestRepository.findTopByRequestNoStartingWithOrderByRequestNoDesc(prefix)
                .map(ApprovalRequest::getRequestNo)
                .map(no -> parseSequence(no, prefix))
                .orElse(0);

        AtomicInteger counter = yearlyCounters.computeIfAbsent(year, y -> new AtomicInteger(dbMax));
        if (counter.get() < dbMax) {
            counter.set(dbMax);
        }

        String candidate;
        do {
            int next = counter.incrementAndGet();
            candidate = String.format("%s%06d", prefix, next);
        } while (requestRepository.existsByRequestNo(candidate));

        return candidate;
    }

    private int parseSequence(String requestNo, String prefix) {
        try {
            return Integer.parseInt(requestNo.substring(prefix.length()));
        } catch (RuntimeException ex) {
            return 0;
        }
    }
}

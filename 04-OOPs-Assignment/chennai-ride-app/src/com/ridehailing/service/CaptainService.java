package com.ridehailing.service;

import com.ridehailing.model.user.Captain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class CaptainService {
    private final Map<String, Captain> captains = new LinkedHashMap<>();

    public Captain register(Captain captain) {
        Objects.requireNonNull(captain, "Captain cannot be null");
        captains.put(captain.getId(), captain);
        return captain;
    }

    public Captain findById(String id) {
        return captains.get(id);
    }

    public List<Captain> findAll() {
        return new ArrayList<>(captains.values());
    }
}

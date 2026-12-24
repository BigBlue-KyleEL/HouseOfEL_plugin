package com.houseofel.weaponsext;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The list here = what the pack builder made. */
class LeekEntitiesTest {
    @Test
    void sameAsThePack() throws IOException {
        try (var in = LeekEntitiesTest.class.getResourceAsStream("/leek_fx.txt")) {
            var pack = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(l -> "hel_weapons:v2_" + l.split(" ")[0]).collect(Collectors.toCollection(TreeSet::new));
            assertEquals(pack, new TreeSet<>(LeekEntities.ALL));
        }
    }
}

package org.sawiq.collins.paper.util;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class LangFilesTest {

    private static YamlConfiguration lang(String name) {
        return YamlConfiguration.loadConfiguration(new File("src/main/resources/lang/" + name + ".yml"));
    }

    private static Map<String, Object> texts(YamlConfiguration c) {
        Map<String, Object> all = c.getValues(true);
        all.values().removeIf(v -> !(v instanceof String));
        return all;
    }

    private static Set<String> variables(Object text) {
        Set<String> found = new TreeSet<>();
        Matcher m = Pattern.compile("\\{\\w+}").matcher((String) text);
        while (m.find()) found.add(m.group());
        return found;
    }

    @Test
    void bothLanguagesHaveTheSameTextsAndVariables() {
        Map<String, Object> en = texts(lang("en")), ru = texts(lang("ru"));
        assertFalse(en.isEmpty());
        assertEquals(new TreeSet<>(en.keySet()), new TreeSet<>(ru.keySet()));
        en.forEach((key, text) -> assertEquals(variables(text), variables(ru.get(key)), key));
    }
}

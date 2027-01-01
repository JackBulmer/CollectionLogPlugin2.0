package collectionlog.collections;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Finds entries that are new in the plugin but not in a server's own, older copy of a collection file. */
final class MissingEntries {
    private MissingEntries() {
    }

    /**
     * An entry such as "WITHER:6829" counts as present if the server has the same name or the same ID, so
     * a server that uses another head or another name for a mob doesn't get a second one.
     *
     * @return the plugin's entries that the server doesn't have, in the plugin's order
     */
    static List<String> find(List<String> serverEntries, List<String> pluginEntries) {
        Set<String> known = new HashSet<>();
        serverEntries.forEach(entry -> known.addAll(getParts(entry)));

        List<String> missing = new ArrayList<>();
        for (String entry : pluginEntries) {
            if (getParts(entry).stream().noneMatch(known::contains)) {
                missing.add(entry);
            }
        }
        return missing;
    }

    private static List<String> getParts(String entry) {
        int separator = entry.lastIndexOf(':');
        return separator < 0 ? List.of(entry) : List.of(entry.substring(0, separator), entry.substring(separator));
    }
}

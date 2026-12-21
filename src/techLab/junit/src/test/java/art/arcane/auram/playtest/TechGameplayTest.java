package art.arcane.auram.playtest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import static org.junit.Assert.*;

@RunWith(Parameterized.class)
public final class TechGameplayTest {
    private static final List<String> CASES = List.of("unlock", "purchase", "I", "II", "III", "off");
    private static final Path RESULTS = Path.of(System.getenv("LAB_RESULTS"));
    private static final List<String> GROUPS = List.of(System.getenv("LAB_GROUPS").split(","));
    private static final Map<String,List<Entry>> traces = new LinkedHashMap<>();
    private record Entry(String[] fields) {
        boolean matches(String event, String id) {
            return fields[1].equals(event) && fields[2].equals(id);
        }
    }

    @Parameterized.Parameters(name="{0}__{1}")
    public static List<Object[]> rows() throws Exception {
        List<Object[]> tests = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of("effects.tsv"))) {
            String[] row = line.split("\t");
            if (!GROUPS.contains(row[0])) continue;
            if (row[1].startsWith("auram:")) {
                for (String name : CASES) tests.add(new Object[]{row[1],name,row});
            } else tests.add(new Object[]{row[1],"scenario",row});
        }
        return tests;
    }

    @BeforeClass
    public static void launch() throws Exception {
        var command = new ProcessBuilder(System.getenv("LAB_PYTHON"), "-u", "run.py", RESULTS.resolve("server").toString(),
                String.join(",", GROUPS), "--pack", System.getenv("LAB_PACK"), "--java", System.getenv("LAB_JAVA"),
                "--manifest", System.getenv("LAB_MANIFEST"));
        String prior = System.getenv("LAB_RECEIPTS");
        long started = System.nanoTime();
        int status = prior == null ? command.redirectErrorStream(true).redirectOutput(RESULTS.resolve("launch.log").toFile()).start().waitFor() : 0;
        Path server = prior == null ? RESULTS.resolve("server") : Path.of(prior);
        System.out.printf("%s %s: %s (%d seconds), exit %d%n", prior == null ? "Launched" : "Read", GROUPS, server, (System.nanoTime()-started)/1000000000L, status);
        assertTrue("No verified server. Check the console log; exit " + status, Files.isRegularFile(server.resolve("verified.json")));
        System.out.println(Files.readString(server.resolve("verified.json")));
        try (var folders = Files.list(server)) {
            Path lab = folders.filter(path -> path.getFileName().toString().startsWith("chronos-")).findFirst().orElseThrow();
            for (String group : GROUPS) {
                Path file = lab.resolve(group + ".trace");
                if (Files.isRegularFile(file)) traces.put(group, Files.readAllLines(file).stream()
                        .map(line -> new Entry(line.split("\t"))).toList());
            }
        }
        if (traces.size() == GROUPS.size()) assertEquals("Server process", 0, status);
    }

    private final String id;
    private final String name;
    private final String[] row;

    public TechGameplayTest(String id, String name, String[] row) {
        this.id = id;
        this.name = name;
        this.row = row;
    }

    private void requireChecks(List<Entry> entries, String required) {
        var checks = entries.stream().filter(entry -> entry.fields[1].equals("check"))
                .map(entry -> entry.fields[2]).toList();
        for (String marker : required.split(";")) {
            assertTrue(id+" "+name+": missing gameplay assertion: "+marker, checks.stream().anyMatch(text -> text.contains(marker)));
        }
    }

    @Test
    public void gameplay() {
        List<Entry> trace = traces.get(row[0]);
        assertNotNull(row[0] + " did not finish; see its failure trace and console.log", trace);
        if (name.equals("scenario")) {
            requireChecks(trace, row[2]);
            return;
        }
        var paid = trace.stream().filter(entry -> entry.matches("paid",id)).toList();
        assertEquals(List.of("1", "2", "3"),paid.stream().map(entry -> entry.fields[3]).toList());
        String owner = paid.get(0).fields[5];
        switch (name) {
            case "unlock" -> {
                var before = trace.subList(0,trace.indexOf(paid.get(0)));
                assertTrue("payer locked before personal proof", before.stream().anyMatch(entry -> entry.matches("denied",id) && entry.fields[3].equals(owner)));
                assertTrue("other player denied", trace.stream().anyMatch(entry -> entry.matches("denied",id) && !entry.fields[3].equals(owner)));
            }
            case "purchase" -> {
                for (int index=0; index<3; index++) {
                    var values=paid.get(index).fields;
                    assertEquals(owner,values[5]);
                    assertEquals("Knowledge",index==2 ? "4" : "3",values[6]);
                    assertEquals("Power",index==0 ? "1" : "0",values[7]);
                }
            }
            case "off" -> {
                for (int rank=1; rank<=3; rank++) assertEquals("active="+rank+" muted=0 restored="+rank, paid.get(rank-1).fields[4]);
            }
            default -> {
                int rank = CASES.indexOf(name)-1;
                int start = trace.indexOf(paid.get(rank-1))+1;
                int end = start;
                while (end<trace.size() && !trace.get(end).fields[1].equals("paid")) end++;
                requireChecks(trace.subList(start,end),row[rank+1]);
            }
        }
    }
}

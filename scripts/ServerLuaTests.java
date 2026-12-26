import java.nio.file.*;
import java.util.Arrays;
import se.krka.kahlua.j2se.*;
import se.krka.kahlua.luaj.compiler.LuaCompiler;
import se.krka.kahlua.stdlib.*;
import se.krka.kahlua.vm.*;

/** Run the Lua harness on the game's Kahlua VM without initializing a game or a network. */
class ServerLuaTests {
    public static void main(String[] args) throws Exception {
        var platform = J2SEPlatform.getInstance();
        var env = platform.newTable();
        env.rawset("_G", env);
        MathLib.register(platform, env);
        BaseLib.register(env);
        CoroutineLib.register(platform, env);
        StringLib.register(platform, env);
        TableLib.register(platform, env);
        var vm = new KahluaThread(platform, env);
        KahluaUtil.setupLibraryText(env, vm, Path.of(args[0], "stdlib.lua").toFile());
        Path root = Path.of("mod/42");
        var files = platform.newTable();
        env.rawset("files", files);
        try (var paths = Files.walk(root.resolve("media"))) {
            for (Path path : paths.filter(Files::isRegularFile).toList()) {
                String name = root.relativize(path).toString().replace('\\', '/');
                if (!name.endsWith(".json") && !name.endsWith(".lua")) continue;
                String source = Files.readString(path);
                files.rawset(name, source);
                if (name.endsWith(".lua")) LuaCompiler.loadstring(source, name, env);
            }
        }
        env.rawset("loadModule", (JavaFunction)(frame, n) -> {
            String name = (String)frame.get(0);
            try { return frame.push(LuaCompiler.loadstring((String)files.rawget(name), name, env)); }
            catch (Exception e) { throw new IllegalArgumentException(name, e); }
        });
        env.rawset("copySave", (JavaFunction)(frame,n) -> frame.push(copySave((KahluaTable)frame.get(0))));
        var test = LuaCompiler.loadstring(Files.readString(Path.of("scripts/test_server.lua")), "test_server.lua", env);
        var result = vm.pcall(test, new Object[0]);
        if (!Boolean.TRUE.equals(result[0]) || result.length < 2 || !Boolean.TRUE.equals(result[1]))
            throw new AssertionError(Arrays.toString(result));
        System.out.println("[PASS] Kahlua ServerLuaTests: gameplay, teams, cooldowns and profiles");
    }
    // Validate the game's persistence types and rebuild nested tables without shared references.
    private static KahluaTable copySave(KahluaTable source) {
        var copy=J2SEPlatform.getInstance().newTable();
        var it=source.iterator();
        while (it.advance()) {
            Object key=it.getKey(),value=it.getValue();
            if (!KahluaTableImpl.canSave(key,value)) throw new AssertionError("Cannot persist " + key);
            copy.rawset(key,value instanceof KahluaTable table ? copySave(table) : value);
        }
        return copy;
    }
}

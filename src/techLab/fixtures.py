import re

FAMILIES = {
    'T08': ('integrator', 65),
    'T01': ('networking', 97),
    'T03': ('draconicevolution', 123),
    'T04': ('enderio', 146),
    'T05': ('extremereactors', 165),
    'T06': ('engineer', 201),
    'T07': ('industrialforegoing/progression', 227),
    'T09': ('mekanism', 258),
}


def host(text, line, family, height):
    text = re.sub(r'^package (.*);', r'package art.arcane.auram.playtest;\nimport \1.*;', text)
    text = re.sub(r'^@Mod.EventBusSubscriber.*$', '', text, flags=re.M)
    text = re.sub(
        r'    @Mod.EventBusSubscriber.*?    @SubscribeEvent\n    public static void tick',
        '    public static void tick',
        text,
        flags=re.S,
    )
    text = re.sub(r'        if \(!Boolean.getBoolean.*?return;\n', '', text)
    text = re.sub(
        r'server.halt\(false\);(?=\n        }\n    }\n\n    private static ServerPlayer join)',
        'throw new AssertionError(error);',
        text,
    )
    text = text.replace('server.halt(false);', 'TechLab.finish();')
    text = re.sub(
        r'            if \(player != null\) player.connection.tick\(\);.*?switch \(\+\+ticks\)',
        '            if (ticks == 5 && !TechLab.ready()) return;\n            switch (++ticks)',
        text,
        flags=re.S,
    )
    text = text.replace(
        'var connection = new Connection', 'TechLab.track(actor);\n        var connection = new Connection'
    )
    text = text.replace(
        'public SocketAddress getRemoteAddress()',
        'public boolean isMemoryConnection() { return true; }\n\n'
        '            public SocketAddress getRemoteAddress()',
    )
    text = text.replace(
        'PacketSendListener listener) {',
        'PacketSendListener listener) {\n                TechLab.packet(actor, packet);',
    )
    text = text.replace('"127.0.0.1", 10000);', '"127.0.0.1", 10000 + actor.getId());')
    guest = 'veteran' if line == 'T08' else 'visitor'
    start = text.index('\n', text.index(f'{guest} = join('))
    text = text[:start] + '\n                }\n                case 6 -> {' + text[start:]
    text = text.replace(', 165, ', f', {height}, ')
    text = text.replace(
        '"cost of " + perk);',
        '"cost of " + perk);\n'
        f'        TechLab.bought(player, perk, rank, {family}.class, '
        'knowledge - profile.skill(SKILL).knowledge(), profile.power() - power);',
    )
    text = text.replace('"unearned " + perk);', '"unearned " + perk);\n        TechLab.locked(actor, perk);')
    return text.replace(
        'if (!valid) throw new AssertionError(reason);',
        'if (!valid) throw new AssertionError(reason);\n        TechLab.observed(reason);',
    )


def package_access(text, package):
    ticks = (
        'RescueCapsule|FloatingFarm|LaserProspectus|HouseCall|TunnelStride|WorkOrder|BlackStart|'
        'FieldDistillery|LongShot|Freewheel|CoolantReserve|FuelCycle|IslandGrid'
    )
    text = re.sub(rf'\b({ticks})\.tick\(player\)', rf'TechLab.call("{package}.\1", "tick", player)', text)
    for name, method, cast in [
        ('FieldWorkshop', 'is', '(boolean) '),
        ('FieldKit', 'is', '(boolean) '),
        ('StormRailgun', 'tap', '(boolean) '),
        ('PriorityFreight', 'reserved', '(boolean) '),
        ('ExtremismProgress', 'bind', ''),
        ('PlantControls', 'tick', ''),
    ]:
        text = text.replace(f'{name}.{method}(', f'{cast}TechLab.call("{package}.{name}", "{method}", ')
    text = text.replace(
        'IntegratorControls.offhand(player) instanceof PromiseCard',
        f'TechLab.call("{package}.IntegratorControls", "offhand", player).getClass().getSimpleName().equals("PromiseCard")',
    )
    for choice, lookup in [('choice', 'inputs::get'), ('card', 'id -> null')]:
        text = text.replace(
            f'CircuitReplay.capture({choice}, {lookup}, reader -> null)',
            f'TechLab.call("{package}.CircuitReplay", "capture", {choice}, '
            f'(java.util.function.IntFunction<IVariableFacade>) {lookup}, '
            '(java.util.function.Function<Object, Object>) reader -> null)',
        )
    return re.sub(
        r'(frozen|TechLab.call\(.*?CircuitReplay.*?\))\.report\(line ->',
        r'TechLab.invoke(\1, "report", (java.util.function.Consumer<Component>) line ->',
        text,
    )


def scenarios(text, line):
    if line == 'T08':
        text = re.sub(
            r'var result = profile.learn\(SURVEY,.*?"learn " \+ rank\);',
            'buy(SURVEY, rank);',
            text,
            flags=re.S,
        )
    elif line == 'T01':
        text = text.replace(
            'var freight = cargo.removeItem(0, 2);', 'Freight.run(visitor, player, cargo, plan.copy());'
        )
        text = text.replace(
            'freight.getCount() == 2 && cargo.countItem(Items.BRICKS) == 0', 'cargo.isEmpty()'
        )
    elif line == 'T04':
        text = text.replace(
            'if (ticks > 35) run(server);',
            'if (ticks == 36) run(server);\n'
            '                    if (ticks > 36) Rescue.tick(visitor, ticks);',
        )
        text = text.replace('TechLab.finish();', 'Rescue.start(visitor, base.east(16).above(18));')
    elif line == 'T05':
        text = text.replace(
            'private static int ticks;',
            'private static int ticks;\n'
            '    private static final Plume plume = new Plume();\n    private static boolean shutdown;',
        )
        text = text.replace(
            'if (ticks > 35) run(server);',
            '''if (ticks > 35) {
                        plume.tick(visitor, ticks, shutdown);
                        if (!shutdown) run(server);
                    }''',
        )
        text = text.replace(
            'TechLab.packet(actor, packet);',
            'TechLab.packet(actor, packet);\n' '                if (actor == visitor) plume.receive(packet);',
        )
        text = text.replace(
            'reactor.getFuelHeat().set(705);',
            'plume.verify(reactor.isMachineActive(), reactor.getFuelHeatValue().getAsDouble());\n'
            '        reactor.getFuelHeat().set(705);',
        )
        text = text.replace('release(ALARM);', 'plume.stillHot();\n        release(ALARM);')
        text = text.replace('TechLab.finish();', 'shutdown = true;')
    elif line == 'T07':
        text = text.replace(
            'id("charge_recovery");\n        var pos = base.east(8);',
            'id("charge_recovery");\n        var pos = base.east(10).south(8);',
        )
        text = text.replace('drill.createStack(0, 500, false)', 'drill.createStack(0, 5000, false)')
        text = text.replace(
            '"sealed stairs");', '"sealed stairs, fuel " + fuel + " -> " + drill.getFuelFromStack(stack));'
        )
    return text


def generate(tech, output):
    for line, (folder, height) in FAMILIES.items():
        relative = 'java/art/arcane/auramtechprogression/compat/' + folder
        (source,) = (tech / 'src/integrationTest' / relative).glob('*Fixture.java')
        (family,) = (tech / 'src/main' / relative).glob('*Adaptations.java')
        text = source.read_text()
        package = text.split(';', 1)[0].split()[-1]
        text = host(text, line, family.stem, height)
        text = package_access(text, package)
        (output / source.name).write_text(scenarios(text, line))

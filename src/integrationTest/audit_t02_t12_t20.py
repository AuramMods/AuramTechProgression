import argparse
import csv
import json
import re
import subprocess
from pathlib import Path
from xml.etree import ElementTree
from zipfile import ZipFile


BASELINE = 'd6cd1420a75fd84d31a5ce38528997e18dcf175f'
MAIN = Path(__file__).resolve().parents[1] / 'main'
TECH = MAIN / 'java/art/arcane/auramtechprogression'
CONFIG = 'mixins.auramtechprogression.json'
FAMILIES = {
    'T02': ('create/progression', 'create.progression'),
    'T12': ('projectred', 'projectred'),
    'T13': ('projecte', 'projecte.progression'),
    'T14': ('psionic', 'psionic'),
    'T15': ('quantum', 'quantum'),
    'T16': ('storagous', 'storagous'),
    'T17': ('satiscraftory', 'optimization'),
    'T18': ('thermal', 'thermodynamics'),
    'T19': ('forging', 'tconstruct.progression'),
    'T20': ('accounting', 'tomsstorage.progression'),
}

EFFECTS = {
    'creationist/millstone_clock': ('forward still turning at 39 ticks', 'reverse drive', 'coupled reverse handoff'),
    'creationist/mixer_dwell': ('read-only batch preview', 'simulated and real wrong input returned', 'second mixer waits without spending'),
    'creationist/spout_metering': ('two normal fills', 'moving fire doused', 'water dry crops once'),
    'creationist/dispatch_clock': ('untrained helper seals return', 'damaged original in repair request', "helper returns original to sender's next station"),
    'creationist/air_metering': ('fall arrested for ten air', 'moving seat caught', 'jump inherits motion'),
    'creationist/rail_stoker': ('train waits full ten seconds', 'idle conductor called', 'rescue heads to last connected stop'),
    'creationist/printer_cadence': ('freight debit: placing', 'reload and return: three paid blocks', 'one track placed and paid'),
    'electrician/tool_service': ('inputs bridged and screwdriver paid', 'lift returns gate, holds native output', 'quiet tick installs replacement'),
    'electrician/grid_surveyor': ('all channels and connected side', 'feedback: peak 255 at', 'feedback: last at'),
    'electrician/charger_tuning': ('lever costs 10', 'red pulse propagates only on red', 'recorded lever replayed at real cost'),
    'electrician/plotter_calibration': ('feedback: Green: 3 matching tiles', 'feedback: Changed not gate', 'feedback: 1 × red alloy wire'),
    'electrician/wafer_quality': ('native engine replays two recorded pulses', 'manual replay steps once per click', 'passing regression saved'),
    'electrician/packaging_rhythm': ('comparison leaves original inverter connected', 'spare now drives native output', 'saved regression fails inverter and selects buffer'),
    'equivalence/ledger_scholar': ('rebuilt once from reserve', 'wall, exact refund, no double refund', 'room skips denied cell'),
    'equivalence/deep_divining': ('feedback: Richest:', 'feedback: Bearings meet at', 'two connected ore traded at native prices'),
    'equivalence/klein_calibration': ('sealed balance, limit enforced', 'allowed purchase', 'crew share capped at half'),
    'equivalence/refined_heat': ('debit exactly 100 heat per tick', 'portable unload', 'full furnace cuts off condensing'),
    'equivalence/stepped_condensation': ('refilled after placement', 'draw without inventory', 'native output painted wall and reclaimed block'),
    'equivalence/careful_repair': ('caught just before break', 'matching spare drawn', 'restored original preferred'),
    'psionic/efficient_focus': ('feedback: would use', 'feedback: 1/3', 'real ray preview without edits'),
    'psionic/reserve_tuning': ('prepaid cast', 'fall trigger', 'missing target fallback'),
    'psionic/lingering_constructs': ('light followed creature', 'platform moved with expiry', 'lift moved rider'),
    'psionic/psimetal_tempering': ('target last hit', 'tool remembers both endpoints:', 'paid line'),
    'psionic/sensor_capacitor': ('feedback: attacker:', 'feedback: Dummy replay:', 'both sensors agree'),
    'psionic/loop_stabilizer': ('paid anchor pulse', 'path advanced', 'pulse followed cart'),
    'quantum/luminous_prospecting': ('feedback: minecraft:stone', 'feedback: Watch ', 'feedback: Walk to'),
    'quantum/imprint_recovery': ('scan and read are passive', 'observation held', 'release does not evict second viewer'),
    'quantum/resonant_pairing': ('feedback: watched', 'feedback: Both ends clear', 'queued view applied natively'),
    'quantum/ice_salvage': ('one Blue Ice spent', 'outbound refuses final charge', 'feedback: Departure held'),
    'quantum/cryogenic_recovery': ('feedback: Here: empty | There: 1 blocks', 'changed manifest refuses without charge', 'sealed return spends final charge'),
    'storagous/bus_calibration': ('only new pickups docked', 'separate lines', 'paid wireless dock'),
    'storagous/disk_service': ('real hotbar exchange', 'armor and food exchange', 'Crafter produced missing supplies'),
    'storagous/crafter_timing': ('feedback: Request open', 'feedback: Missing 2', 'auto-start consumed both inputs'),
    'storagous/signal_tuning': ('feedback: inside coverage', 'feedback: Tower offset', 'feedback: edge samples'),
    'storagous/wireless_efficiency': ('paid magnet', 'keep one stack', 'restocked arrows'),
    'optimization/thermal_tuning': ('one low power hiss', 'feedback: Low power', 'blocked output lights control lamp'),
    'optimization/efficient_assembly': ('feedback: Saved 1 recipes', 'switch drains old stock', 'one batch and automatic switch back'),
    'optimization/production_staging': ('whole staged batch', 'second recipe staged', 'oldest order shares second barrel'),
    'optimization/cargo_salvager': ('rider moves along belt', 'rider took splitter exit', 'posted parcel'),
    'optimization/quick_release': ('restored cargo', 'rerouted loaded span', 'temporary bypass takes actual input'),
    'optimization/routing_readout': ('feedback: Blocked splitter', 'divert to existing overflow', '2:1 lane mix'),
    'thermodynamics/calibrated_process': ('charged freeze', 'stairs', 'shatter wave'),
    'thermodynamics/heat_recovery': ('paid meal', 'boiler fuel', 'ProjectE to Thermal uphill launch'),
    'thermodynamics/lean_drive': ('paid light', 'chain shock', 'battery jump'),
    'thermodynamics/water_steward': ('tank irrigated first strip', 'second stop', 'refilled at home'),
    'thermodynamics/pump_tuning': ('reverse flow', 'flush line', 'switch fluid after flush'),
    'thermodynamics/submerged_reserve': ('hose breath', 'reel one', 'reel consenting pair'),
    'forging/hammer_cadence': ('native stair wear', 'cut SHAFT', 'rotated cut'),
    'forging/heat_treat': ('16 smelted then normal', 'strip armor', 'hot wall took remaining coat'),
    'forging/field_patch': ('head changed; old head returned', 'flipped back', 'whole kit with wear and returns'),
    'forging/true_draw': ('first trip', 'two anchors paid', 'snap'),
    'forging/plate_temper': ('escape web with wear', 'pin', 'recall through mob'),
    'forging/slime_tread': ('aimed bounce', 'wall rebound', 'pack launched'),
    'accounting/posting_slip': ('split shift deposit', 'one exact undo', 'receipt delivery to barrel'),
    'accounting/network_survey': ('feedback: 62 available', 'feedback: 5 filtered', 'opened route moved five once'),
    'accounting/scheduled_dispatch': ('pack two lines then hold', 'fill just two missing', 'exact dock delivery'),
    'accounting/steady_signal': ('turns off at high', 'departure holds shortage', 'second refill exactly five'),
    'accounting/portable_desk': ('live pin Iron Ingot', 'pull without menu', 'wireless refill missing four'),
}


def check(condition, message):
    if not condition:
        raise ValueError(message)


def approved(pack):
    proposal = subprocess.check_output(
        ['git', '-C', pack, 'show', f'{BASELINE}:docs/adapt-redesign-proposal.md'], text=True)
    rows = {line: {} for line in FAMILIES}
    for section in re.split(r'^### ', proposal, flags=re.MULTILINE):
        line = section[:3]
        if line not in rows:
            continue
        for row in section.splitlines():
            if not row.startswith('| ['):
                continue
            original, title, unlock, *ranks = row.strip('|').split('|')
            slot = re.search(r'"auram:([a-z_]+/[a-z_]+)"', original).group(1)
            check(slot not in rows[line] and len(ranks) == 3 and all(part.strip() for part in [unlock, *ranks]), row)
            rows[line][slot] = title.replace('**', '').replace('*Rework*', '').strip()
    return rows


def evidence(skill, key, name):
    if skill != 'creationist':
        return [f'{key} locked without proof', f'{key} personal',
                *(f'{key} {rank} paid LEARNED' for rank in range(1, 4))]
    if name == 'Railhead':
        return ['no purchase before proof: CANCELLED', 'paid landing credits only owner',
                *(f'rank {rank}: LEARNED' for rank in range(1, 4))]
    return [f'{name} locked until proof', f'{name} personal proof',
            *(f'{name} purchase {rank}: LEARNED' for rank in range(1, 4))]


def audit_line(line, expected, providers, logs, results):
    folder, group = FAMILIES[line]
    source, = (TECH / 'compat' / folder).glob('*Adaptations.java')
    text = source.read_text()
    skill = re.search(r'id = Id.of\("auram", "(\w+)/"', text).group(1)
    entries = re.findall(r'^ +([A-Z_]+)\("(\w+)", "([^"]+)"', text, re.MULTILINE)
    slots = {f'{skill}/{path}': name for key, path, name in entries}
    check(slots == expected and len(entries) == len(expected) > 0,
          f'{line} registration difference: {slots.items() ^ expected.items()}')
    legacy = re.findall(rf'\b{skill}\.(?:flag|check)\("(\w+)"', providers)
    check(sorted(legacy) == sorted(path for key, path, name in entries), f'{line} legacy provider slots')
    case = 'railhead' if line == 'T02' else skill
    log = (logs / f'{case}.log').read_text()
    label = case.upper()
    end = f']: {label} PASS\n'
    check(log.count(end) == 1 and f']: {label} FAIL' not in log and 'Scenario failed' not in log,
          f'{case} did not finish successfully')
    section = re.split(r'\]: \w+ (?:PASS|FAIL)\n', log.split(end)[0])[-1]
    offset = log.count('\n', 0, log.index(end) - len(section))
    log = section
    suite = f'art.arcane.auram.playtest.{case.capitalize()}Integration'
    report = ElementTree.parse(logs / f'TEST-{suite}.xml').getroot()
    tests = list(report.iter('testcase'))
    check(report.get('failures') == '0' and report.get('errors', '0') == '0'
          and len(tests) == 1 and tests[0].get('classname') == suite and tests[0].get('name') == 'gameplay'
          and not any(node.tag in ('failure', 'error', 'skipped') for node in tests[0]),
          f'{suite}#gameplay missing or unsuccessful')
    for key, path, name in entries:
        slot = f'auram:{skill}/{path}'
        locked, personal, first, second, third = (f'{label} OK {message}' for message in evidence(skill, key, name))
        off = f'OFF {slot}'
        proof = (personal, off) if name == 'Railhead' else (off, personal)
        denied = f'DENIED {slot} then restored'
        disabled = f'DISABLED {slot} then restored'
        unfunded = f'UNFUNDED {slot} retained rank I'
        positions = {}
        cursor = -1
        for message in (locked, *proof, first, denied, disabled, unfunded, second, third):
            token = ']: ' + message + (', power ' if message.endswith(': CANCELLED') else '\n')
            check(log.count(token) == 1, f'{slot}: expected exactly one {message}')
            position = log.index(token)
            check(position > cursor, f'{slot}: out of order: {message}')
            positions[message] = cursor = position
        effects = EFFECTS[f'{skill}/{path}']
        check(len(effects) == 3, f'{slot}: need three rank assertions')
        starts = (positions[unfunded], positions[second], positions[third], len(log))
        for rank, effect in enumerate(effects, 1):
            position = log.find(f']: {label} OK {effect}', starts[rank - 1], starts[rank])
            check(position >= 0, f'{slot} rank {rank}: missing {effect}')
            positions[effect] = position
        markers = (locked, personal, off, denied, disabled, unfunded, first, second, third, *effects)
        numbers = [offset + log.count('\n', 0, positions[message]) + 1 for message in markers]
        results.append((line, slot, name, suite + '#gameplay', case + '.log', *numbers, *effects))
    if line == 'T02':
        for message in ('OFF auram:networking/signal_reach', 'DISABLED auram:networking/signal_reach then restored',
                        'UNFUNDED auram:networking/signal_reach retained rank I',
                        'dispatcher pays for Work Order I', 'Work Order I delivers three to the dispatcher once',
                        'dispatcher earns Work Order II', 'empty terminal cannot debit the plan',
                        'full station leaves the order pending without a debit',
                        'Work Order debits wireless power and delivers the exact bridge checklist',
                        'undelivered station stock stays single while the train is away',
                        'no phantom cargo while train absent', 'emptying the station chest does not order a second bridge',
                        'freight car docked at the ME station', 'native freight arrival with three ME blocks',
                        'in-flight reload', 'rank I stops on departure', 'broken route leaves freight and request intact',
                        'broken route cannot debit the ME cell or terminal again',
                        'distant owner cannot recall', 'rank II recall:', 'native arrival\n',
                        'reload and return: three paid blocks', 'dispatcher pays for Work Order III',
                        'remote station cannot supply follow mode', 'Work Order III pays once for shot 1',
                        'Work Order III pays once for shot 2', 'native cannon spent shot 1', 'native cannon spent shot 2',
                        'finished plan stops follow mode', 'empty car stops train', 'one track placed and paid:',
                        'claim suspends paid impact', 'unloaded outpost restored one paid flight',
                        'claim still protects the reloaded target', 'one impact after chunk reload, no second debit',
                        'Forge denial rolls back', 'FTB claim:', 'legacy provider imports only the pre-login receipt',
                        'legacy proof alone grants no active rank', 'legacy proof cannot override build permission'):
            check(message in log, f'Railhead crossover missing {message}')
    if line == 'T18':
        cursor = 0
        for message in ('EQUIVALENCE OK diamond consumed by condenser', 'EQUIVALENCE OK paid launch heat:',
                        'EQUIVALENCE OK full reservoir leaves heat intact', 'EQUIVALENCE OK one transfer from EMC:',
                        'EQUIVALENCE OK charged reservoir cannot return heat to its source',
                        'EQUIVALENCE OK operator relinquishes charged reservoir',
                        'EQUIVALENCE OK courier picked up the charged reservoir',
                        'THERMODYNAMICS OK rank II cannot launch', 'THERMODYNAMICS OK cart targeted by Heat Exchange',
                        'THERMODYNAMICS OK empty cart refused', 'THERMODYNAMICS OK ProjectE to Thermal uphill launch',
                        'THERMODYNAMICS OK loaded cart climbed to ', 'THERMODYNAMICS OK no repeat launch',
                        'EQUIVALENCE OK spent reservoir cannot refill from the same burn',
                        'EQUIVALENCE OK launch preserves condenser inventory and EMC:'):
            cursor = log.find(']: ' + message, cursor)
            check(cursor >= 0, f'ProjectE / Thermal crossover missing or out of order: {message}')
    print(f'{line} {skill}: {len(entries)} gates, off, denied, disabled and unfunded checks; {3 * len(entries)} paid ranks with effects; {suite}#gameplay')
    folder = TECH / 'mixin' / group.replace('.', '/')
    return {f'{group}.{file.stem}' for file in folder.glob('*.java') if '@Mixin(' in file.read_text()}


def audit_jar(jar, expected):
    prefixes = tuple(group + '.' for folder, group in FAMILIES.values())
    with ZipFile(jar) as archive:
        for config in (json.loads((MAIN / 'resources' / CONFIG).read_text()), json.loads(archive.read(CONFIG))):
            registered = [name for name in config['mixins'] if name.startswith(prefixes)]
            check(set(registered) == expected and len(registered) == len(expected),
                  f'Mixin differences or duplicates: {set(registered) ^ expected}')
            check(not any(name.startswith(prefixes) for name in config.get('client', [])), 'Unexpected client mixin')
        for name in expected:
            archive.getinfo((config['package'] + '.' + name).replace('.', '/') + '.class')
        leaked = [name for name in archive.namelist() if re.search(r'(Fixture|TechPlaytest|RailheadIntegration|CreationistIntegration|BridgeOrder)(?:\$.*)?\.class$', name)]
        check(not leaked, f'Fixtures in production: {leaked}')
    print(f'{len(expected)} packaged common mixins, no fixture classes')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('pack', type=Path)
    parser.add_argument('logs', type=Path)
    parser.add_argument('jar', type=Path)
    parser.add_argument('--tsv', type=Path, help='Write per-slot log line numbers and assertion labels')
    parser.add_argument('--checks', type=Path, help='Write coverage keys after the gameplay and jar audits')
    args = parser.parse_args()
    providers = (TECH / 'contributors/TechLegacyProofs.java').read_text()
    mixins = set()
    results = []
    rows = approved(args.pack)
    check(set(EFFECTS) == {slot for entries in rows.values() for slot in entries}, 'Effect keys differ from proposal')
    for line, expected in rows.items():
        mixins.update(audit_line(line, expected, providers, args.logs, results))
    audit_jar(args.jar, mixins)
    if args.tsv:
        with args.tsv.open('w', newline='') as output:
            writer = csv.writer(output, delimiter='\t')
            writer.writerow(('line', 'slot', 'name', 'test', 'log', 'locked', 'personal', 'off', 'denied', 'disabled',
                             'unfunded', 'paid1', 'paid2', 'paid3', 'effect1', 'effect2', 'effect3', 'check1', 'check2', 'check3'))
            writer.writerows(results)
    if args.checks:
        checks = {slot: dict.fromkeys(('unlock', 'purchase', 'off', 'I', 'II', 'III'), test)
                  for line, slot, name, test, *_ in results}
        for scenario, slot in {'pair:851': 'creationist/printer_cadence', 'scene:879': 'creationist/printer_cadence',
                               'pair:855': 'thermodynamics/heat_recovery'}.items():
            checks[scenario] = {'scenario': checks['auram:' + slot]['III']}
        args.checks.write_text(json.dumps(checks, indent=2) + '\n')


if __name__ == '__main__':
    main()

package art.arcane.auramtechprogression.contributors;

import art.arcane.auram.compat.adapt.LegacyProofs;
import art.arcane.auram.compat.adapt.LegacyUnlocks;

public final class TechLegacyProofs {
    private TechLegacyProofs() {}

    public static void register() {
        LegacyUnlocks.register((player, proofs) -> capture(proofs));
    }

    static void capture(LegacyProofs proofs) {
        var accounting = proofs.line("accounting");
        accounting.flag("posting_slip", "desk/deposit");
        accounting.flag("network_survey", "network/audit");
        accounting.flag("scheduled_dispatch", "routing/dispatch");
        accounting.flag("steady_signal", "stock/signal");
        accounting.flag("portable_desk", "remote/aimed");

        var creationist = proofs.line("creationist");
        creationist.flag("millstone_clock", "work/mill");
        creationist.flag("mixer_dwell", "work/mix");
        creationist.flag("spout_metering", "fluid/fill");
        creationist.flag("dispatch_clock", "freight/pack");
        creationist.flag("air_metering", "gear/air");
        creationist.flag("rail_stoker", "rail/fuel");
        creationist.flag("printer_cadence", "build/paid_shot");

        var draconic = proofs.line("draconic");
        draconic.flag("fusion_timing", "fusion/paid");
        draconic.flag("efficient_link", "energy/link_charge");
        draconic.flag("efficient_release", "tool/bow");
        draconic.flag("shield_recovery", "tool/shield");
        draconic.flag("pearl_reserve", "transport/blink");

        var electrician = proofs.line("electrician");
        electrician.flag("tool_service", "tool/adjusted");
        electrician.check("grid_surveyor", () -> electrician.has("meter/circuit") && electrician.has("wire/installed"));
        electrician.flag("charger_tuning", "charge/transferred");
        electrician.flag("plotter_calibration", "ic/plotted");
        electrician.flag("wafer_quality", "ic/die");
        electrician.flag("packaging_rhythm", "ic/packaged");

        var enderneering = proofs.line("enderneering");
        enderneering.flag("furnace_draft", "generation");
        enderneering.flag("crucible_control", "operation/alloy_smelter");
        enderneering.flag("balanced_rotor", "operation/sag_mill");
        enderneering.flag("culture_clock", "operation/vat");
        enderneering.flag("soul_impedance", "operation/soul_binder");
        enderneering.flag("storm_timing", "operation/weather_obelisk");

        var engineer = proofs.line("engineer");
        engineer.flag("line_surveyor", "wire/connection");
        engineer.flag("coking_practice", "work/coke_oven");
        engineer.flag("glasshouse_timing", "work/cloche");
        engineer.flag("survey_drill_economy", "survey/sample");
        engineer.flag("charge_controller", "work/charging_station");
        engineer.flag("diesel_metering", "work/diesel_generator");

        var equivalence = proofs.line("equivalence");
        equivalence.flag("ledger_scholar", "exchange/burn");
        equivalence.flag("deep_divining", "survey/scan");
        equivalence.flag("klein_calibration", "relay/charge_klein");
        equivalence.flag("refined_heat", "furnace/smelt");
        equivalence.flag("stepped_condensation", "condenser/output");
        equivalence.flag("careful_repair", "repair/action");

        var extremism = proofs.line("extremism");
        extremism.check("metered_fission", () -> extremism.has("reactor/passive") && extremism.has("reactor/burn"));
        extremism.flag("generator_winding", "reactor/reinforced_passive");
        extremism.check("induction_trim", () -> extremism.has("turbine/power") && extremism.has("turbine/steam"));
        extremism.flag("recovery_circuit", "reprocessor/blutonium_ingot");
        extremism.flag("mixer_calibration", "fluidizer/mixing");

        var forging = proofs.line("forging");
        forging.flag("hammer_cadence", "field/harvest");
        forging.flag("heat_treat", "cast/metal");
        forging.flag("field_patch", "work/repair");
        forging.flag("true_draw", "field/ranged");
        forging.flag("plate_temper", "gear/plate");
        forging.flag("slime_tread", "travel/landing");

        var industrialist = proofs.line("industrialist");
        industrialist.flag("rubber_recovery", "work/rubber");
        industrialist.flag("chamber_timing", "work/dissolve");
        industrialist.flag("waterwise_beds", "farm/hydroponic");
        industrialist.flag("laser_economy", "laser/ore");
        industrialist.flag("diverse_brew", "power/diverse");
        industrialist.flag("freight_batching", "transport/items");
        industrialist.flag("charge_recovery", "tools/mining");

        var integrator = proofs.line("integrator");
        integrator.flag("press_momentum", "batch/manual_press");
        integrator.flag("resin_tempering", "batch/manual_basin");
        integrator.flag("frugal_drives", "batch/powered_press");
        integrator.flag("timed_strokes", "batch/powered_basin");
        integrator.check("circuit_survey", () -> integrator.has("part/reader") && (integrator.has("card/operator")
                || proofs.completed("integrateddynamics:logic_operations/arithmetic_addition")));

        var mekanist = proofs.line("mekanist");
        mekanist.flag("low_loss_winding", "work/infuse");
        mekanist.flag("screened_feed", "work/enrich");
        mekanist.flag("parallel_manifold", "work/separate");
        mekanist.flag("survey_return", "work/miner");
        mekanist.flag("service_lamp", "work/service");

        var networking = proofs.line("networking");
        networking.flag("charge_control", "charger/work");
        networking.flag("inscriber_efficiency", "inscriber/work");
        networking.flag("bus_scheduling", "bus/transfer");
        networking.flag("cell_migration", "cell/migrate");
        networking.flag("assembler_tuning", "assembler/work");
        networking.flag("signal_reach", "wireless/open");

        var nuclear = proofs.line("nuclear");
        nuclear.flag("processor_calibration", "shop/process");
        nuclear.flag("sustained_heat", "shop/furnace");
        nuclear.flag("shield_fit", "field/shield");
        nuclear.flag("field_medicine", "field/treat");
        nuclear.flag("filter_tuning", "field/scrub");
        nuclear.flag("wasteland_surefoot", "field/wasteland");

        var optimization = proofs.line("optimization");
        optimization.flag("thermal_tuning", "machine/smelter");
        optimization.flag("efficient_assembly", "machine/craft");
        optimization.flag("production_staging", "machine/multistage");
        optimization.flag("cargo_salvager", "belt/pickup");
        optimization.flag("quick_release", "belt/dismantle");
        optimization.flag("routing_readout", "route/smart");

        var pneumatics = proofs.line("pneumatics");
        pneumatics.flag("pump_technique", "air/manual_cycle");
        pneumatics.flag("photolithography", "circuit/exposed");
        pneumatics.flag("charge_coupler", "air/charged_item");
        pneumatics.flag("efficient_drill", "tools/drilled");
        pneumatics.check("boot_regulation", () -> pneumatics.has("armor/lift") || proofs.completed("pneumaticcraft:flight"));
        pneumatics.flag("propeller_trim", "drone/export");

        var psionic = proofs.line("psionic");
        psionic.flag("efficient_focus", "cast/manual");
        psionic.check("reserve_tuning", () -> psionic.has("cad/reserve_used") && psionic.has("cad/battery"));
        psionic.flag("lingering_constructs", "construct/timed");
        psionic.flag("psimetal_tempering", "cast/tool");
        psionic.flag("sensor_capacitor", "cast/sensor");
        psionic.flag("loop_stabilizer", "cast/loop_ended");

        var quantum = proofs.line("quantum");
        quantum.flag("luminous_prospecting", "mine/luminous");
        quantum.check("imprint_recovery", () -> quantum.has("imprint/observer_dependent_block") || quantum.has("imprint/quantum_block"));
        quantum.check("resonant_pairing", () -> quantum.has("pair/qblock") || quantum.has("pair/computer"));
        quantum.flag("ice_salvage", "coolant/refill");
        quantum.flag("cryogenic_recovery", "swap/cargo");

        var storagous = proofs.line("storagous");
        storagous.flag("bus_calibration", "bus/transfer");
        storagous.flag("disk_service", "disk/service");
        storagous.flag("crafter_timing", "craft/execute");
        storagous.flag("signal_tuning", "wireless/open");
        storagous.flag("wireless_efficiency", "wireless/paid");

        var thermodynamics = proofs.line("thermodynamics");
        thermodynamics.flag("calibrated_process", "batch/any");
        thermodynamics.flag("heat_recovery", "generation/any");
        thermodynamics.flag("lean_drive", "tool/mined");
        thermodynamics.flag("water_steward", "water/crops");
        thermodynamics.flag("pump_tuning", "fluid/any");
        thermodynamics.flag("submerged_reserve", "cart/air");
    }
}

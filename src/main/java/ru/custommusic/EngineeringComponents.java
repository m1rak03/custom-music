package ru.custommusic;
import java.util.List;
import net.neoforged.neoforge.registries.DeferredRegister;
/** Real workshop stock with stable IDs; all material uses are data-pack recipes. */
public final class EngineeringComponents {
    private EngineeringComponents(){}
    public static final List<String> IDS=List.of(
        "cm_cpu_die",
        "cm_cpu_package",
        "cm_memory_ic",
        "cm_memory_board",
        "cm_motherboard",
        "cm_cooling_fin",
        "cm_cooling_module",
        "cm_power_capacitor",
        "cm_power_regulator",
        "cm_chassis_rail",
        "cm_display_driver",
        "cm_backlight_strip",
        "cm_lithium_cell",
        "cm_battery_pack",
        "cm_laptop_hinge",
        "cm_input_matrix",
        "cm_controller_shell",
        "cm_thumbstick",
        "cm_controller_pcb",
        "cm_haptic_motor",
        "cm_ferrite_core",
        "cm_radio_filter",
        "cm_rf_module",
        "cm_direction_sensor",
        "cm_locator_processor",
        "cm_navigation_board",
        "cm_lens_element",
        "cm_optical_coupler",
        "cm_switch_bank",
        "cm_acoustic_damper");
    static void register(DeferredRegister.Items items){for(String id:IDS)items.registerSimpleItem(id);}
}

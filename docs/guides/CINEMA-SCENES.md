# Cinema controller: reusable scenes

Open the controller and choose **Scenes**. Four numbered slots are shared on this block; clicking a slot previews it. The displayed screen and source computer coordinates are offsets from this controller. **Save** records its bound screen/projector, the computer currently routed into it, screen brightness/aspect and the idle/show redstone levels. To overwrite or delete an occupied slot, confirm first. Save captures the setup you previewed: if another player changes the slot or the setup, select the slot again.

**Stage** reapplies the saved screen, authorised source computer and visual/light settings. It does not turn a screen on, change its media or playlist, seek, or press Play. Use the ordinary **Start** button separately. A scene does not store a URL or movie. Source selection takes effect with the normal wired network update.

A scene is available only on a powered, loaded source computer and a currently connected, accessible display within normal settings reach. A screen with active playback cannot be restaged. A broken, replaced, out-of-scope or unloaded device, stale menu, expired preview or changed slot is rejected without partially applying a scene. Placement identity and dimension are checked against a bounded visible wired view. The bank persists with the controller in its world; it is not exported in a portable block or sent in tracking updates. A future/damaged bank is preserved without edits.

## Optional gradual lighting

The main controller screen has a **Gradual lighting** toggle. It is off by default: existing installations keep their immediate light levels. Enable it while idle. Start then moves the controller's own redstone output toward the show setting by at most two strength levels every ten game ticks. Redstone-powered cinema lamps react to the actual signal. Stop, a stopped video or a disconnected device starts the return to the pre-show signal. Choosing a different idle level explicitly changes that return target.

If another system overrides the controller output during the transition, the controller leaves the new signal alone instead of restoring a stale value. The option cannot be toggled during a show or return. Scene capture and staging are unavailable until the transition finishes. The transition stays with the placed controller on world save, but a moved or replaced controller cannot resume another placement's transition.

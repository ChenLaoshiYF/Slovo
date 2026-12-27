import { UIAbility } from '@kit.AbilityKit';
import { KeyboardAvoidMode, window } from '@kit.ArkUI';

export default class EntryAbility extends UIAbility {
  onWindowStageCreate(stage: window.WindowStage): void {
    // getUIContext requires a mounted UIContent, even when the window already exists.
    stage.loadContent('pages/Index', (error) => {
      if (error.code) {
        console.error('Slovo could not load its first page. Error ' + error.code);
        return;
      }
      try {
        const win = stage.getMainWindowSync();
        const ui = win.getUIContext();
        ui.setKeyboardAvoidMode(KeyboardAvoidMode.RESIZE);
        const inset = (): void => {
          const bars = win.getWindowAvoidArea(window.AvoidAreaType.TYPE_SYSTEM);
          const cut = win.getWindowAvoidArea(window.AvoidAreaType.TYPE_CUTOUT);
          const bottom = win.getWindowAvoidArea(window.AvoidAreaType.TYPE_NAVIGATION_INDICATOR);
          const topPx = Math.max(bars.topRect.height, cut.topRect.height);
          const basePx = Math.max(bottom.bottomRect.height, bars.bottomRect.height);
          AppStorage.setOrCreate<number>('slovoTop', ui.px2vp(topPx));
          AppStorage.setOrCreate<number>('slovoBottom', ui.px2vp(basePx));
        };
        win.on('avoidAreaChange', () => { inset(); });
        inset();
      } catch (_) {
        // The stage may have closed while its page was loading.
        console.warn('Slovo will keep the system keyboard layout.');
      }
    });
  }
}

import { media } from '@kit.MediaKit';
import { resourceManager } from '@kit.LocalizationKit';
import { Card } from './Learning';

export class Voice {
  private player?: media.AVPlayer;
  private opened: boolean = false;
  private serial: Promise<void> = Promise.resolve();
  private generation: number = 0;

  private async release(manager: resourceManager.ResourceManager): Promise<void> {
    const player = this.player;
    this.player = undefined;
    try {
      if (player) await player.release();
    } finally {
      if (this.opened) {
        this.opened = false;
        await manager.closeRawFd('voices.mp3');
      }
    }
  }

  stop(manager: resourceManager.ResourceManager): void {
    this.generation++;
    this.serial = this.serial.then(() => this.release(manager)).catch(() => {});
  }

  play(manager: resourceManager.ResourceManager, card: Card, failed: () => void): void {
    this.stop(manager);
    const id = this.generation;
    const onFailure = (): void => {
      if (id !== this.generation) return;
      this.stop(manager);
      failed();
    };
    this.serial = this.serial.then(async () => {
      if (id !== this.generation) return;
      const data = await manager.getRawFd('voices.mp3');
      this.opened = true;
      const player = await media.createAVPlayer();
      this.player = player;
      if (id !== this.generation) return;
      player.on('error', onFailure);
      player.on('stateChange', (state: string) => {
        if (id !== this.generation) return;
        if (state === 'initialized') player.prepare().catch(onFailure);
        if (state === 'prepared') player.play().catch(onFailure);
        if (state === 'completed') this.stop(manager);
      });
      player.fdSrc = { fd: data.fd, offset: data.offset + card.start, length: card.size };
    }).catch(onFailure);
  }
}

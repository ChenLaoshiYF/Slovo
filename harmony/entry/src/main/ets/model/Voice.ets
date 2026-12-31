import { media } from '@kit.MediaKit';
import { resourceManager } from '@kit.LocalizationKit';
import { Card } from './Learning';

export class Voice {
  private player?: media.AVPlayer;
  private opened: boolean = false;
  private path: string = 'voices.mp3';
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
        await manager.closeRawFd(this.path);
      }
    }
  }

  stop(manager: resourceManager.ResourceManager): void {
    this.generation++;
    this.serial = this.serial.then(() => this.release(manager)).catch(() => {});
  }

  play(manager: resourceManager.ResourceManager, card: Card, failed: () => void): void {
    this.excerpt(manager, 'voices.mp3', card.start, card.size, failed);
  }

  excerpt(manager: resourceManager.ResourceManager, path: string, start: number, size: number, failed: () => void): void {
    this.stop(manager);
    const id = this.generation;
    const onFailure = (): void => {
      if (id !== this.generation) return;
      this.stop(manager);
      failed();
    };
    this.serial = this.serial.then(async () => {
      if (id !== this.generation) return;
      const data = await manager.getRawFd(path);
      this.path = path;
      this.opened = true;
      if (id !== this.generation) return;
      if (size <= 0 || start < 0 || start + size > data.length) {
        onFailure();
        return;
      }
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
      player.fdSrc = { fd: data.fd, offset: data.offset + start, length: size };
    }).catch(onFailure);
  }
}

import { http } from '@kit.NetworkKit';
import { Turn } from './Learning';

interface ChatResponse {
  choices: ChatChoice[];
}

interface ChatChoice {
  message: Turn;
}

interface RequestBody {
  model: string;
  messages: Turn[];
  temperature: number;
  max_tokens: number;
  enable_thinking?: boolean;
}

export const SERVICES: string[] = ['通义千问', 'DeepSeek'];
const MODELS: string[] = ['qwen-plus', 'deepseek-flash'];
const URLS: string[] = [
  'https://dashscope.aliyuncs.com/compatible-mode/v1/chat/completions',
  'https://api.deepseek.com/chat/completions'
];

export class Coach {
  private pending?: http.HttpRequest;

  cancel(): void {
    this.pending?.destroy();
    this.pending = undefined;
  }

  async reply(service: number, secret: string, messages: Turn[]): Promise<string> {
    const client = http.createHttp();
    this.pending = client;
    const body: RequestBody = {
      model: MODELS[service], messages: messages, temperature: 0.25, max_tokens: 900
    };
    if (service === 0) body.enable_thinking = false;
    try {
      const response = await client.request(URLS[service], {
        method: http.RequestMethod.POST,
        header: { 'Content-Type': 'application/json', 'Authorization': 'Bearer ' + secret },
        extraData: JSON.stringify(body),
        expectDataType: http.HttpDataType.STRING,
        connectTimeout: 10000,
        readTimeout: 55000,
        usingCache: false
      });
      if (response.responseCode === 401 || response.responseCode === 403) {
        throw new Error('密钥与当前服务不匹配，请检查后重试。');
      }
      if (response.responseCode === 429 || response.responseCode === 402) {
        throw new Error('服务暂时限流或可用额度不足。');
      }
      if (response.responseCode !== 200) throw new Error('服务暂时不可用，请稍后再试。');
      const payload = JSON.parse(response.result as string) as ChatResponse;
      const answer = payload.choices?.[0]?.message?.content?.trim();
      if (!answer) throw new Error('未收到完整回答，请重试。');
      return answer;
    } finally {
      if (this.pending === client) this.cancel();
    }
  }
}

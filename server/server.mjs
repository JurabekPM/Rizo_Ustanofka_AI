import { isIPv4 } from 'node:net';
import { pathToFileURL } from 'node:url';
import { createVoiceLabGateway } from './data/voice-lab-gateway.mjs';
import { createTranscriptionService } from './domain/transcription.mjs';
import { createHttpServer } from './presentation/http-server.mjs';

export function createRizoServer({ apiKey, voiceLabUrl, allowedClients, getLanAddress }) {
  const provider = createVoiceLabGateway({ apiKey, baseUrl: voiceLabUrl });
  const transcriptions = createTranscriptionService(provider);
  return createHttpServer({ transcriptions, allowedClients, getLanAddress });
}

function isPrivateAddress(address) {
  if (!isIPv4(address)) return false;
  const [first, second] = address.split('.').map(Number);
  return first === 10 || (first === 192 && second === 168) || (first === 172 && second >= 16 && second <= 31);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const apiKey = process.env.VOICELAB_API_KEY?.trim();
  const port = Number(process.env.PORT ?? 8787);
  const lanHost = process.env.RIZO_LAN_HOST?.trim();
  const lanClients = (process.env.RIZO_LAN_CLIENTS || '').split(',').map(value => value.trim()).filter(Boolean);
  const lanPort = 8788;
  if (lanHost && (!isPrivateAddress(lanHost) || !lanClients.length || !lanClients.every(isPrivateAddress))) {
    throw new Error('The Wi-Fi listener requires a private IPv4 address and a list of allowed phones.');
  }

  let lanAddress;
  const server = createRizoServer({ apiKey, getLanAddress: () => lanAddress });
  server.listen(port, '127.0.0.1', () => {
    console.log(`Rizo: http://127.0.0.1:${server.address().port}`);
    if (!apiKey) console.log('VoiceLab kaliti sozlanmagan. Qo‘lda kiritish ishlaydi.');
  });
  if (lanHost) {
    const lanServer = createRizoServer({ apiKey, allowedClients: new Set([lanHost, ...lanClients]) });
    lanServer.on('error', error => console.error('Rizo Wi-Fi listener:', error.code));
    lanServer.listen(lanPort, lanHost, () => {
      lanAddress = `${lanHost}:${lanPort}`;
      console.log(`Rizo Wi-Fi: http://${lanAddress}`);
    });
  }
}

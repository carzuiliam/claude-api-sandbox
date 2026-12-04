export interface Config {
    agentName: string;
    schemaName: string;
    streaming: boolean;
    thinking: boolean;
    effort: string;
    citations: boolean;
};

export class ConfigService {

    getConfig = async (): Promise<Config> => {
        const response = await fetch('/api/config');

        if (!response.ok) {
            throw new Error(`Failed to load config (status ${response.status}).`);
        }

        return response.json();
    };

    saveConfig = async (_config: Config) => {
        const response = await fetch('/api/config', {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(_config),
        });

        if (!response.ok) {
            throw new Error(`Failed to save config (status ${response.status}).`);
        }
    };
};

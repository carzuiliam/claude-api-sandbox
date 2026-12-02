export interface Agent {
    name: string;
    hasSchema: boolean;
};

export class AgentService {

    getAgents = async (): Promise<Agent[]> => {
        const response = await fetch('/api/agents');

        if (!response.ok) {
            throw new Error(`Failed to load agents (status ${response.status}).`);
        }

        return response.json();
    };
};

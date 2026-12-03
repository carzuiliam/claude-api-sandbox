export class AgentService {

    getAgents = async (): Promise<string[]> => {
        const response = await fetch('/api/agents');

        if (!response.ok) {
            throw new Error(`Failed to load agents (status ${response.status}).`);
        }

        return response.json();
    };
};

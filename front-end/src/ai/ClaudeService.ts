export interface ClaudeMessage {
    role: "user" | "assistant";
    content: string;
    toolUsed?: boolean;
};

export class ClaudeService {
    // Optional params
    private agentName: string;
    private useAgentSchema: boolean;

    constructor() {
        this.agentName = '';
        this.useAgentSchema = false;
    };

    setAgentName = (_agentName: string) => {
        this.agentName = _agentName;
    };

    setUseAgentSchema = (_useAgentSchema: boolean) => {
        this.useAgentSchema = _useAgentSchema;
    };

    // Errors come back as ProblemDetail; prefer its detail over the status code.
    request = async (_path: string, _init?: RequestInit): Promise<Response> => {
        const response = await fetch(`/api/chat${_path}`, _init);

        if (!response.ok) {
            const problem: { detail?: string } | null = await response.json().catch(() => null);

            throw new Error(problem?.detail ?? `Request failed with status ${response.status}.`);
        }

        return response;
    };

    buildMessageRequest = (_message: string): RequestInit => ({
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            message: _message,
            agentName: this.agentName,
            useAgentSchema: this.useAgentSchema,
        }),
    });

    reset = async () => {
        await this.request('', { method: 'DELETE' });
    };

    sendMessage = async (_message: string): Promise<ClaudeMessage> => {
        const response = await this.request('/messages', this.buildMessageRequest(_message));

        return response.json();
    };

    sendMessageStream = async (_message: string, _onText: (text: string) => void): Promise<ClaudeMessage | null> => {
        const response = await this.request('/messages/stream', this.buildMessageRequest(_message));
        const reader = response.body!.pipeThrough(new TextDecoderStream()).getReader();

        while (true) {
            const { done, value } = await reader.read();

            if (done) {
                break;
            }

            _onText(value);
        }

        return this.getLastMessage();
    };

    getLastMessage = async (): Promise<ClaudeMessage | null> => {
        const response = await fetch('/api/chat/last-message');

        return response.ok ? response.json() : null;
    };
};

export interface Citation {
    title: string;
    url: string | null;
};

export interface ClaudeMessage {
    role: "user" | "assistant";
    content: string;
    citations?: Citation[];
    toolUsed?: boolean;
};

// Raw message of the API history, as the back-end sends it.
export interface StackMessage {
    role: "user" | "assistant";
    content: unknown;
};

export class ClaudeService {
    // Internal params
    private listeners: Set<(messages: StackMessage[]) => void>;

    constructor() {
        this.listeners = new Set();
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

    // Subscribes to history changes; returns a function that unsubscribes.
    onMessagesChange = (_listener: (messages: StackMessage[]) => void) => {
        this.listeners.add(_listener);
        this.refreshMessages();

        return () => {
            this.listeners.delete(_listener);
        };
    };

    // Fetches the history from the back-end and notifies the listeners.
    refreshMessages = async () => {
        try {
            const response = await this.request('/messages');
            const messages: StackMessage[] = await response.json();

            this.listeners.forEach((listener) => listener(messages));
        } catch (error) {
            console.error('Failed to load the message stack:', error);
        }
    };

    buildMessageRequest = (_message: string, _fileIds: string[]): RequestInit => ({
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ message: _message, fileIds: _fileIds }),
    });

    reset = async () => {
        await this.request('', { method: 'DELETE' });
        await this.refreshMessages();
    };

    sendMessage = async (_message: string, _fileIds: string[] = []): Promise<ClaudeMessage> => {
        try {
            const response = await this.request('/messages', this.buildMessageRequest(_message, _fileIds));

            return await response.json();
        } finally {
            this.refreshMessages();
        }
    };

    sendMessageStream = async (_message: string, _onText: (text: string) => void, _fileIds: string[] = []): Promise<ClaudeMessage | null> => {
        try {
            const response = await this.request('/messages/stream', this.buildMessageRequest(_message, _fileIds));
            const reader = response.body!.pipeThrough(new TextDecoderStream()).getReader();

            while (true) {
                const { done, value } = await reader.read();

                if (done) {
                    break;
                }

                _onText(value);
            }

            return await this.getLastMessage();
        } finally {
            this.refreshMessages();
        }
    };

    getLastMessage = async (): Promise<ClaudeMessage | null> => {
        const response = await fetch('/api/chat/last-message');

        return response.ok ? response.json() : null;
    };
};

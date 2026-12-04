export interface UploadedFile {
    id: string;
    filename: string;
    mimeType: string;
    sizeBytes: number;
};

export class UploadService {

    // Errors come back as ProblemDetail; prefer its detail over the status code.
    request = async (_path: string, _init: RequestInit): Promise<Response> => {
        const response = await fetch(`/api/files${_path}`, _init);

        if (!response.ok) {
            const problem: { detail?: string } | null = await response.json().catch(() => null);

            throw new Error(problem?.detail ?? `Request failed with status ${response.status}.`);
        }

        return response;
    };

    upload = async (_file: File): Promise<UploadedFile> => {
        const body = new FormData();

        body.append('file', _file);

        const response = await this.request('', { method: 'POST', body });

        return response.json();
    };

    delete = async (_id: string) => {
        await this.request(`/${_id}`, { method: 'DELETE' });
    };
};

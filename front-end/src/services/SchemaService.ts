export class SchemaService {

    getSchemas = async (): Promise<string[]> => {
        const response = await fetch('/api/schemas');

        if (!response.ok) {
            throw new Error(`Failed to load schemas (status ${response.status}).`);
        }

        return response.json();
    };
};

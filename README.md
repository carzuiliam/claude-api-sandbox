# Claude API Playground

This project is a sandbox I use to study the Claude API. It contains a simple chat interface, built in React (`front-end`), which talks to a Spring Boot API (`back-end`) that calls Claude through the official Anthropic SDK.

## Utilized Material

- **React** with **TypeScript**, used to build the chat interface;
- **Vite**, used as the dev server, including a proxy that forwards `/api` requests to the back-end;
- **Material UI** with **tss-react**, used for components and styling;
- **Spring Boot** with **Java 25**, used to build the API that holds the conversation, the agents, and the tools;
- **Anthropic Java SDK** (`com.anthropic:anthropic-java`), used to call the Claude API.

## How to Run

1. In `back-end`, copy `.env.example` to `.env` and fill in your `ANTHROPIC_API_KEY`;
2. Still in `back-end`, run `./mvnw spring-boot:run`. The API starts at `http://localhost:8080`;
3. In `front-end`, install the dependencies with `npm install`;
4. Still in `front-end`, run `npm start`. The chat opens at `http://localhost:3000`.

## Additional Info

This project will always be under construction, since it follows my studies. Don't worry if anything on it changes. 😅

## License

The available source codes here are under the MIT License (see the attached `LICENSE` file for more details). Any questions can be submitted to my email: carloswilldecarvalho@outlook.com.

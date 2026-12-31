import { setupServer } from "msw/node";

/** The fake backend. Each test adds the answers it needs; any other request fails the test. */
export const server = setupServer();

export const API = "http://api.test";

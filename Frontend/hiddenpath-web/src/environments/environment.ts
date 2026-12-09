/**
 * Local settings. Every backend call goes through the api-gateway, which finds the
 * services in Eureka: <gatewayUrl>/<service-id>/api/...
 */
export const environment = {
  gatewayUrl: 'http://localhost:8888',
  keycloak: {
    url: 'http://localhost:8180',
    realm: 'hiddenpath',
    clientId: 'hiddenpath-frontend',
  },
};

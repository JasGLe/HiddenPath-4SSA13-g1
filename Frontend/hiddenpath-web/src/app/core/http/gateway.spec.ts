import { cleanParams, serviceUrl } from './gateway';

describe('gateway helpers', () => {
  it('builds a service URL behind the api-gateway', () => {
    expect(serviceUrl('user-reputation-service')).toBe('http://localhost:8888/user-reputation-service/api');
  });

  it('drops empty query params', () => {
    expect(cleanParams({ a: 1, b: null, c: undefined, d: '', e: 'x', f: false })).toEqual({ a: 1, e: 'x', f: false });
  });
});

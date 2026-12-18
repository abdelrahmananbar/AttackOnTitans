package game.gui;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A minimal JSON reader for the asset metadata files, to avoid a library dependency. */
final class Json
{
	private final String s;
	private int i;

	private Json(String s)
	{
		this.s = s;
	}

	static Object parse(String text)
	{
		Json p = new Json(text);
		Object v = p.value();
		p.ws();
		if (p.i != p.s.length())
		{
			throw new IllegalArgumentException("Trailing characters at " + p.i);
		}
		return v;
	}

	@SuppressWarnings("unchecked")
	static Map<String, Object> obj(Object o, String key)
	{
		return (Map<String, Object>) ((Map<String, Object>) o).get(key);
	}

	static double num(Object o, String key)
	{
		return ((Number) ((Map<?, ?>) o).get(key)).doubleValue();
	}

	static double num(Object o, String key, int index)
	{
		return ((Number) ((List<?>) ((Map<?, ?>) o).get(key)).get(index)).doubleValue();
	}

	private void ws()
	{
		while (i < s.length() && Character.isWhitespace(s.charAt(i)))
		{
			i++;
		}
	}

	private Object value()
	{
		ws();
		char c = s.charAt(i);
		if (c == '{')
		{
			Map<String, Object> m = new LinkedHashMap<>();
			i++;
			ws();
			if (s.charAt(i) == '}')
			{
				i++;
				return m;
			}
			while (true)
			{
				ws();
				String key = string();
				ws();
				expect(':');
				m.put(key, value());
				ws();
				if (s.charAt(i) == ',')
				{
					i++;
					continue;
				}
				expect('}');
				return m;
			}
		}
		if (c == '[')
		{
			List<Object> l = new ArrayList<>();
			i++;
			ws();
			if (s.charAt(i) == ']')
			{
				i++;
				return l;
			}
			while (true)
			{
				l.add(value());
				ws();
				if (s.charAt(i) == ',')
				{
					i++;
					continue;
				}
				expect(']');
				return l;
			}
		}
		if (c == '"')
		{
			return string();
		}
		if (s.startsWith("true", i))
		{
			i += 4;
			return Boolean.TRUE;
		}
		if (s.startsWith("false", i))
		{
			i += 5;
			return Boolean.FALSE;
		}
		if (s.startsWith("null", i))
		{
			i += 4;
			return null;
		}
		int start = i;
		while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0)
		{
			i++;
		}
		return Double.parseDouble(s.substring(start, i));
	}

	private String string()
	{
		expect('"');
		StringBuilder b = new StringBuilder();
		while (s.charAt(i) != '"')
		{
			char c = s.charAt(i++);
			if (c == '\\')
			{
				char e = s.charAt(i++);
				switch (e)
				{
				case 'n':
					b.append('\n');
					break;
				case 't':
					b.append('\t');
					break;
				case 'u':
					b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
					i += 4;
					break;
				default:
					b.append(e);
				}
			}
			else
			{
				b.append(c);
			}
		}
		i++;
		return b.toString();
	}

	private void expect(char c)
	{
		if (s.charAt(i) != c)
		{
			throw new IllegalArgumentException("Expected '" + c + "' at " + i);
		}
		i++;
	}
}

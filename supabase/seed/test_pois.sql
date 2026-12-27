insert into public.pois (title, description, category_id, location, created_by)
select v.title, v.description || ' (test data)', c.id,
       extensions.st_setsrid(extensions.st_makepoint(v.lng, v.lat), 4326)::extensions.geography, null
from (values
    ('Golden Gate Bridge Vista Point', 'Classic view of the bridge from the Marin side.', 'Viewpoint', 37.8324, -122.4795),
    ('Battery Spencer', 'Old battery above the bridge; best at sunrise and in fog.', 'Viewpoint', 37.8277, -122.4834),
    ('Painted Ladies', 'Victorian houses on Alamo Square with the skyline behind.', 'Architecture', 37.7762, -122.4328),
    ('Lands End Labyrinth', 'Stone labyrinth on the cliffs at Lands End.', 'Nature', 37.7878, -122.5056),
    ('Coit Tower', 'Art deco tower on Telegraph Hill with murals inside.', 'Landmark', 37.8024, -122.4058),
    ('Clarion Alley Murals', 'Ever-changing murals in the Mission District.', 'Street art', 37.7630, -122.4219),
    ('Baker Beach', 'Beach with the Golden Gate Bridge in the frame.', 'Beach', 37.7936, -122.4836),
    ('Twin Peaks Summit', 'Panorama of the whole city, great at night.', 'Viewpoint', 37.7544, -122.4477),
    ('Stanford Main Quad', 'Sandstone arcades and Memorial Church.', 'Architecture', 37.4275, -122.1697),
    ('Hoover Tower', 'Landmark tower with an observation deck.', 'Landmark', 37.4276, -122.1665),
    ('Palo Alto Baylands', 'Marsh boardwalks and birds at the bay edge.', 'Nature', 37.4590, -122.1060),
    ('Shoreline Lake', 'Lake and park near Mountain View, calm at sunset.', 'Nature', 37.4320, -122.0890)
) as v(title, description, category, lat, lng)
join public.categories c on c.name = v.category;
